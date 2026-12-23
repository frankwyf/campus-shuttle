package app.shuttle;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static app.shuttle.TransitService.*;

@Service
class RebookingService {
    record Leg(int position, String tripId, String bookingId, String bookingState, Integer seat) {}
    record Draft(String id, String originalBookingId, boolean closed, List<Leg> legs) {}
    record Remaining(String origin, String destination, long departure, List<JourneyPlanner.JourneyOption> options) {}
    private final JdbcTemplate db;
    private final TransitService transit;
    private final JourneyPlanner planner;

    RebookingService(JdbcTemplate db, TransitService transit, JourneyPlanner planner) {
        this.db = db;
        this.transit = transit;
        this.planner = planner;
    }

    // Serialize draft creation and confirmation with account disable and booking.
    private void lockAccount(String account) {
        var roles = db.query("SELECT account_role,enabled FROM accounts WHERE id=? FOR UPDATE",
            (r,n) -> "PASSENGER".equals(r.getString(1)) && r.getBoolean(2), account);
        if (roles.isEmpty() || !roles.getFirst())
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN);
    }

    private Draft read(String account, String id, boolean lock) {
        var rows = db.query("SELECT original_booking_id,closed FROM rebooking_drafts WHERE id=? AND account_id=?" +
            (lock ? " FOR UPDATE" : ""), (r,n) -> new Object[]{r.getString(1),r.getBoolean(2)}, id, account);
        if (rows.isEmpty()) throw missing();
        var row = rows.getFirst();
        var legs = db.query("SELECT l.leg_position,l.trip_id,l.booking_id,b.booking_state,b.seat_number " +
            "FROM rebooking_legs l LEFT JOIN bookings b ON b.id=l.booking_id WHERE l.draft_id=? ORDER BY l.leg_position",
            (r,n) -> new Leg(r.getInt(1),r.getString(2),r.getString(3),r.getString(4),
                r.getObject(5) == null ? null : r.getInt(5)), id);
        return new Draft(id,(String)row[0],(boolean)row[1],legs);
    }

    @Transactional(readOnly=true)
    public List<Draft> list(String account) {
        return db.query("SELECT id FROM rebooking_drafts WHERE account_id=? AND closed=FALSE ORDER BY created_at,id",
            (r,n) -> r.getString(1), account).stream().map(id -> read(account,id,false)).toList();
    }

    @Transactional
    public Draft create(String account, String original, List<String> trips) {
        if (trips.isEmpty() || trips.size() > 16 || trips.stream().distinct().count() != trips.size()) throw conflict();
        lockAccount(account);
        var existing = db.query("SELECT id FROM rebooking_drafts WHERE account_id=? AND original_booking_id=? AND closed=FALSE",
            (r,n) -> r.getString(1), account, original);
        if (!existing.isEmpty()) {
            var draft = read(account,existing.getFirst(),true);
            if (!draft.legs().stream().map(Leg::tripId).toList().equals(trips)) throw conflict();
            return draft;
        }
        var disruption = transit.disruption(account,original);
        boolean matches = planner.alternatives(disruption).stream().anyMatch(option ->
            option.journey().legs().stream().map(JourneyPlanner.Leg::tripId)
                .filter(java.util.Objects::nonNull).toList().equals(trips));
        if (!matches) throw conflict();
        String id = id();
        db.update("INSERT INTO rebooking_drafts(id,account_id,original_booking_id,created_at,closed) VALUES (?,?,?,?,FALSE)",
            id,account,original,now());
        for (int i=0; i<trips.size(); i++)
            db.update("INSERT INTO rebooking_legs(draft_id,leg_position,trip_id,request_key) VALUES (?,?,?,?)",
                id,i,trips.get(i),id());
        return read(account,id,false);
    }

    @Transactional
    public Draft confirm(String account, String id, int position, String tripId, int seat) {
        lockAccount(account);
        var draft = read(account,id,true);
        if (draft.closed() || position < 0 || position >= draft.legs().size()) throw conflict();
        var leg = draft.legs().get(position);
        if (!leg.tripId().equals(tripId)) throw conflict();
        if (leg.bookingId() != null) {
            if (leg.seat() == null || leg.seat() != seat) throw conflict();
            return draft;
        }
        if (draft.legs().stream().anyMatch(l -> l.position() < position && !("CONFIRMED".equals(l.bookingState()) || "BOARDED".equals(l.bookingState()))))
            throw conflict();
        String key = db.queryForObject("SELECT request_key FROM rebooking_legs WHERE draft_id=? AND leg_position=?",
            String.class,id,position);
        var booking = transit.book(account,leg.tripId(),seat,key);
        db.update("UPDATE rebooking_legs SET booking_id=? WHERE draft_id=? AND leg_position=?",
            booking.id(),id,position);
        return read(account,id,false);
    }

    private Remaining remaining(String account, Draft draft) {
        if (draft.closed()) throw conflict();
        var disruption = transit.disruption(account,draft.originalBookingId());
        String origin = disruption.originId();
        long departure = now();
        boolean unconfirmed = false;
        for (var leg : draft.legs()) {
            if (leg.bookingId() == null) { unconfirmed = true; break; }
            if (!"CONFIRMED".equals(leg.bookingState()) && !"BOARDED".equals(leg.bookingState())) throw conflict();
            var trips = transit.referencedTrips(List.of(leg.tripId()));
            if (trips.isEmpty()) throw conflict();
            var trip = trips.getFirst();
            origin = trip.destinationId();
            departure = Math.max(departure,trip.arrival()+120);
        }
        if (!unconfirmed) throw conflict();
        return new Remaining(origin,disruption.destinationId(),departure,
            planner.availableOptions(origin,disruption.destinationId(),departure));
    }

    @Transactional(readOnly=true)
    public Remaining remaining(String account, String id) {
        return remaining(account,read(account,id,false));
    }

    @Transactional
    public Draft replan(String account, String id, List<String> trips) {
        if (trips.isEmpty() || trips.size() > 16 || trips.stream().distinct().count() != trips.size()) throw conflict();
        lockAccount(account);
        var draft = read(account,id,true);
        var remaining = remaining(account,draft);
        boolean matches = remaining.options().stream().anyMatch(option ->
            option.journey().legs().stream().map(JourneyPlanner.Leg::tripId)
                .filter(java.util.Objects::nonNull).toList().equals(trips));
        if (!matches) throw conflict();
        int prefix = (int)draft.legs().stream().filter(l -> l.bookingId() != null).count();
        if (prefix + trips.size() > 16) throw conflict();
        db.update("DELETE FROM rebooking_legs WHERE draft_id=? AND booking_id IS NULL",id);
        for (int i=0;i<trips.size();i++)
            db.update("INSERT INTO rebooking_legs(draft_id,leg_position,trip_id,request_key) VALUES (?,?,?,?)",
                id,prefix+i,trips.get(i),id());
        return read(account,id,false);
    }

    @Transactional
    public Draft close(String account, String id) {
        lockAccount(account);
        read(account,id,true);
        db.update("UPDATE rebooking_drafts SET closed=TRUE WHERE id=?",id);
        return read(account,id,false);
    }
}
