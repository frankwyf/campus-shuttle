package app.shuttle;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
class TransitService {
    record Stop(String id, String name, Double latitude, Double longitude) {}
    record Trip(String id, String originId, String destinationId, long departure, long arrival, int capacity, String vehicle) {}
    record TripCursor(long departure, String id) {}
    record TripPage(List<Trip> items, TripCursor next) {}
    record Booking(String id, String tripId, int seat, String state) {}
    record Availability(String state, int availableSeats, List<Integer> seats) {}
    record TripCancellation(String tripId, String reason, long createdAt, String category) {}
    record Disruption(String bookingId, String tripId, String originId, String destinationId,
                      long departure, String category, String reason, long cancelledAt) {}
    record Ticket(String code, long expiresAt) {}
    record Notice(String id, String body, long createdAt) {}
    record Grant(String observerId, String observerName, long expiresAt) {}
    record EvidenceStatus(String id, String state, int seats, Long observedAt, String freshness, long delay) {}
    record TripStatus(String tripId, long scheduledArrival, long predictedArrival, Long observedAt, boolean stale,
                      int delaySeconds, Double latitude, Double longitude) {}
    record Observation(String passengerId, String tripId, String state, Long observedAt) {}

    // Shared by both observer read paths. Disabled accounts never confer access.
    private static final String ACTIVE_GRANTS = " FROM observer_grants g " +
        "JOIN accounts p ON p.id=g.passenger_id AND p.enabled=TRUE " +
        "JOIN accounts o ON o.id=g.observer_id AND o.enabled=TRUE ";
    private final JdbcTemplate db;
    private final AuthService auth;

    TransitService(JdbcTemplate db, AuthService auth) {
        this.db = db;
        this.auth = auth;
    }

    static long now() { return Instant.now().getEpochSecond(); }
    static String id() { return UUID.randomUUID().toString(); }
    static ResponseStatusException missing() { return new ResponseStatusException(NOT_FOUND); }
    static ResponseStatusException conflict() { return new ResponseStatusException(CONFLICT); }

    private void lockActive(String id, String role) {
        var found = db.query("SELECT account_role,enabled FROM accounts WHERE id=? FOR UPDATE",
            (r,n) -> new Object[]{r.getString(1),r.getBoolean(2)}, id);
        if (found.isEmpty() || !(boolean)found.getFirst()[1] || !role.equals(found.getFirst()[0]))
            throw new ResponseStatusException(FORBIDDEN);
    }

    List<Stop> stops() {
        return db.query("SELECT id, name, latitude, longitude FROM stops ORDER BY name",
            (r, n) -> new Stop(r.getString(1), r.getString(2),
                r.getObject(3) == null ? null : r.getDouble(3), r.getObject(4) == null ? null : r.getDouble(4)));
    }

    List<Trip> trips(long from, long until) {
        return db.query("SELECT id, origin_id, destination_id, departure, arrival, capacity, vehicle FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id) AND departure >= ? AND departure <= ? ORDER BY departure, id",
            (r, n) -> new Trip(r.getString(1), r.getString(2), r.getString(3), r.getLong(4), r.getLong(5), r.getInt(6), r.getString(7)), from, until);
    }

    TripPage tripPage(long from, Long afterDeparture, String afterId, int limit) {
        String sql = "SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle FROM trips " +
            "WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id) " +
            "AND departure>=? AND departure<=?";
        var args = new java.util.ArrayList<Object>(List.of(from,from+172800));
        if (afterDeparture != null) {
            sql += " AND (departure>? OR (departure=? AND id>?))";
            args.add(afterDeparture); args.add(afterDeparture); args.add(afterId);
        }
        sql += " ORDER BY departure,id LIMIT ?";
        args.add(limit+1);
        var rows = db.query(sql, (r,n) -> new Trip(r.getString(1),r.getString(2),r.getString(3),
            r.getLong(4),r.getLong(5),r.getInt(6),r.getString(7)), args.toArray());
        if (rows.size() <= limit) return new TripPage(rows,null);
        var items = List.copyOf(rows.subList(0,limit));
        var last = items.getLast();
        return new TripPage(items,new TripCursor(last.departure(),last.id()));
    }

    List<Trip> referencedTrips(List<String> ids) {
        if (ids.isEmpty()) return List.of();
        var result = new java.util.ArrayList<Trip>();
        for (String id : ids.stream().distinct().toList()) {
            result.addAll(db.query("SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle FROM trips WHERE id=? AND NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id)",
                (r,n) -> new Trip(r.getString(1),r.getString(2),r.getString(3),r.getLong(4),r.getLong(5),r.getInt(6),r.getString(7)), id));
        }
        return result;
    }

    List<Trip> assistantTrips(long now, List<String> stops) {
        String sql = "SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id) AND departure>=? AND departure<=?";
        var args = new java.util.ArrayList<Object>(List.of(now, now + 172800));
        if (!stops.isEmpty()) {
            String marks = String.join(",", java.util.Collections.nCopies(stops.size(), "?"));
            sql += " AND (origin_id IN (" + marks + ") OR destination_id IN (" + marks + "))";
            args.addAll(stops); args.addAll(stops);
        }
        return db.query(sql + " ORDER BY departure,id LIMIT 5",
            (r,n) -> new Trip(r.getString(1),r.getString(2),r.getString(3),r.getLong(4),r.getLong(5),r.getInt(6),r.getString(7)), args.toArray());
    }

    List<Trip> matchingTrips(long from, String origin, String destination) {
        String sql = "SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id) AND departure>=? AND departure<=?";
        var args = new java.util.ArrayList<Object>(List.of(from, from + 172800));
        if (origin != null) { sql += " AND origin_id=?"; args.add(origin); }
        if (destination != null) { sql += " AND destination_id=?"; args.add(destination); }
        String order = destination != null && origin == null ? "arrival,id" : "departure,id";
        return db.query(sql + " ORDER BY " + order + " LIMIT 5",
            (r,n) -> new Trip(r.getString(1),r.getString(2),r.getString(3),r.getLong(4),r.getLong(5),r.getInt(6),r.getString(7)), args.toArray());
    }

    @Transactional
    public Booking book(String account, String trip, int seat, String key) {
        lockActive(account, "PASSENGER");
        var tripRows = db.query("SELECT capacity, departure FROM trips WHERE id=? FOR UPDATE",
            (r, n) -> new long[] { r.getInt(1), r.getLong(2) }, trip);
        if (tripRows.isEmpty()) throw missing();
        var previous = db.query("SELECT id, trip_id, seat_number, booking_state FROM bookings WHERE account_id=? AND request_key=?",
            (r, n) -> new Booking(r.getString(1), r.getString(2), r.getInt(3), r.getString(4)), account, key);
        if (!previous.isEmpty()) {
            Booking booking = previous.getFirst();
            if (!booking.tripId().equals(trip) || booking.seat() != seat) throw conflict();
            return booking;
        }
        if (cancelled(trip)) throw conflict();
        long[] limits = tripRows.getFirst();
        if (limits[1] <= now() || seat < 1 || seat > limits[0]) throw conflict();
        Integer occupied = db.queryForObject("SELECT COUNT(*) FROM seat_claims WHERE trip_id=? AND seat_number=?", Integer.class, trip, seat);
        if (occupied != null && occupied > 0) throw conflict();
        String bookingId = id();
        try {
            db.update("INSERT INTO bookings(id, account_id, trip_id, seat_number, booking_state, request_key) VALUES (?, ?, ?, ?, 'CONFIRMED', ?)",
                bookingId, account, trip, seat, key);
            db.update("INSERT INTO seat_claims(trip_id, seat_number, booking_id) VALUES (?, ?, ?)", trip, seat, bookingId);
        } catch (DataIntegrityViolationException e) {
            throw conflict();
        }
        audit(account, "BOOKED", bookingId);
        return new Booking(bookingId, trip, seat, "CONFIRMED");
    }

    List<Booking> bookings(String account) {
        return db.query("SELECT id, trip_id, seat_number, booking_state FROM bookings WHERE account_id=? ORDER BY id",
            (r, n) -> new Booking(r.getString(1), r.getString(2), r.getInt(3), r.getString(4)), account);
    }

    private String lockBooking(String booking, String account) {
        return db.query("SELECT booking_state FROM bookings WHERE id=? AND account_id=? FOR UPDATE",
            (r, n) -> r.getString(1), booking, account).stream().findFirst().orElseThrow(TransitService::missing);
    }

    @Transactional
    public void cancel(String account, String booking) {
        String state = lockBooking(booking, account);
        if (state.equals("CANCELLED")) return;
        if (!state.equals("CONFIRMED")) throw conflict();
        db.update("UPDATE bookings SET booking_state='CANCELLED', cancellation_source='PASSENGER', ticket_hash=NULL, ticket_expires=NULL WHERE id=?", booking);
        db.update("DELETE FROM seat_claims WHERE booking_id=?", booking);
        audit(account, "CANCELLED", booking);
    }

    @Transactional
    public Ticket ticket(String account, String booking) {
        lockActive(account, "PASSENGER");
        if (!lockBooking(booking, account).equals("CONFIRMED")) throw conflict();
        Long departure = db.queryForObject("SELECT t.departure FROM trips t JOIN bookings b ON b.trip_id=t.id WHERE b.id=?", Long.class, booking);
        long expiry = Math.min(now() + 300, departure == null ? 0 : departure);
        if (expiry <= now()) throw conflict();
        String code = auth.randomToken();
        db.update("UPDATE bookings SET ticket_hash=?, ticket_expires=? WHERE id=?", AuthService.hash(code), expiry, booking);
        audit(account, "TICKET_ISSUED", booking);
        return new Ticket(code, expiry);
    }

    private List<Disruption> disruptions(String passenger, String booking) {
        String sql = "SELECT b.id,t.id,t.origin_id,t.destination_id,t.departure,c.public_category,c.created_at " +
            "FROM bookings b JOIN trips t ON t.id=b.trip_id JOIN trip_cancellations c ON c.trip_id=t.id " +
            "WHERE b.account_id=? AND b.booking_state='CANCELLED' AND b.cancellation_source='TRIP'";
        if (booking != null) sql += " AND b.id=?";
        sql += " ORDER BY c.created_at DESC,b.id";
        Object[] args = booking == null ? new Object[]{passenger} : new Object[]{passenger, booking};
        return db.query(sql, (r,n) -> new Disruption(r.getString(1),r.getString(2),r.getString(3),r.getString(4),
            r.getLong(5),r.getString(6),publicReason(r.getString(6)),r.getLong(7)), args);
    }

    List<Disruption> disruptions(String passenger) { return disruptions(passenger, null); }

    Disruption disruption(String passenger, String booking) {
        return disruptions(passenger, booking).stream().findFirst().orElseThrow(TransitService::missing);
    }

    private boolean cancelled(String trip) {
        return db.queryForObject("SELECT COUNT(*) FROM trip_cancellations WHERE trip_id=?", Integer.class, trip) > 0;
    }

    Availability availability(String trip) {
        var rows = db.query("SELECT capacity,departure FROM trips WHERE id=?",
            (r,n) -> new long[]{r.getInt(1),r.getLong(2)}, trip);
        if (rows.isEmpty()) throw missing();
        var row = rows.getFirst();
        if (cancelled(trip)) return new Availability("CANCELLED", 0, List.of());
        if (row[1] <= now()) return new Availability("DEPARTED", 0, List.of());
        var occupied = db.query("SELECT seat_number FROM seat_claims WHERE trip_id=?", (r,n) -> r.getInt(1), trip);
        var free = java.util.stream.IntStream.rangeClosed(1, (int)row[0]).filter(n -> !occupied.contains(n)).boxed().toList();
        return new Availability(free.isEmpty() ? "FULL" : "AVAILABLE", free.size(), free);
    }

    java.util.Map<String, EvidenceStatus> evidenceStatus(List<String> ids, long checkedAt) {
        if (ids.isEmpty()) return java.util.Map.of();
        if (ids.size() > 32) throw new ResponseStatusException(BAD_REQUEST);
        String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        var rows = db.query("SELECT t.id,t.capacity,t.departure,c.trip_id,v.observed_at,v.delay_seconds," +
            "(SELECT COUNT(*) FROM seat_claims s WHERE s.trip_id=t.id) FROM trips t " +
            "LEFT JOIN trip_cancellations c ON c.trip_id=t.id LEFT JOIN telemetry v ON v.trip_id=t.id " +
            "WHERE t.id IN (" + placeholders + ")", (r,n) -> {
                String id = r.getString(1);
                Long observed = r.getObject(5) == null ? null : r.getLong(5);
                String freshness = observed == null || observed > checkedAt ? "UNKNOWN" :
                    checkedAt - observed > 120 ? "STALE" : "RECENT";
                int seats = Math.max(0, r.getInt(2) - r.getInt(7));
                String state = r.getString(4) != null ? "CANCELLED" : r.getLong(3) <= checkedAt ?
                    "DEPARTED" : seats == 0 ? "FULL" : "AVAILABLE";
                return new EvidenceStatus(id, state, seats, observed, freshness,
                    freshness.equals("RECENT") ? r.getLong(6) : 0);
            }, ids.toArray());
        return rows.stream().collect(java.util.stream.Collectors.toMap(EvidenceStatus::id, row -> row));
    }

    private static String publicReason(String category) {
        return switch (category) {
            case "VEHICLE" -> "Vehicle unavailable";
            case "WEATHER" -> "Weather disruption";
            case "OPERATIONS" -> "Operational disruption";
            default -> "Service disruption";
        };
    }

    List<TripCancellation> cancellations(boolean internal) {
        return db.query("SELECT trip_id,reason,created_at,public_category FROM trip_cancellations ORDER BY created_at DESC LIMIT 100",
            (r,n) -> new TripCancellation(r.getString(1), internal ? r.getString(2) : publicReason(r.getString(4)),
                r.getLong(3), r.getString(4)));
    }

    @Transactional
    public void cancelTrip(String trip, String reason, String actor) {
        cancelTrip(trip, reason, "OTHER", actor);
    }

    @Transactional
    public void cancelTrip(String trip, String reason, String category, String actor) {
        var departures = db.query("SELECT departure FROM trips WHERE id=? FOR UPDATE", (r,n) -> r.getLong(1), trip);
        if (departures.isEmpty()) throw missing();
        if (cancelled(trip)) return;
        if (departures.getFirst() <= now()) throw conflict();
        if (!List.of("VEHICLE", "WEATHER", "OPERATIONS", "OTHER").contains(category)) throw conflict();
        db.update("INSERT INTO trip_cancellations(trip_id,actor_id,reason,created_at,public_category) VALUES (?,?,?,?,?)",
            trip, actor, reason, now(), category);
        // Lock bookings before claims, matching passenger cancellation and ticket operations.
        db.query("SELECT id FROM bookings WHERE trip_id=? AND booking_state='CONFIRMED' FOR UPDATE",
            (r,n) -> r.getString(1), trip);
        db.update("DELETE FROM seat_claims WHERE trip_id=? AND booking_id IN (SELECT id FROM bookings WHERE trip_id=? AND booking_state='CONFIRMED')", trip, trip);
        db.update("UPDATE bookings SET booking_state='CANCELLED',cancellation_source='TRIP',ticket_hash=NULL,ticket_expires=NULL WHERE trip_id=? AND booking_state='CONFIRMED'", trip);
        audit(actor, "TRIP_CANCELLED", trip);
    }

    @Transactional
    public void board(String inspector, String trip, String code) {
        lockActive(inspector, "INSPECTOR");
        var trips = db.query("SELECT id FROM trips WHERE id=? FOR UPDATE", (r,n) -> r.getString(1), trip);
        if (trips.isEmpty()) throw missing();
        if (cancelled(trip)) throw conflict();
        Integer assigned = db.queryForObject("SELECT COUNT(*) FROM inspector_assignments WHERE inspector_id=? AND trip_id=?",
            Integer.class, inspector, trip);
        if (assigned == null || assigned == 0) throw new ResponseStatusException(FORBIDDEN);
        var rows = db.query("SELECT id, trip_id, booking_state, ticket_expires FROM bookings WHERE ticket_hash=? FOR UPDATE",
            (r, n) -> new Object[] {r.getString(1), r.getString(2), r.getString(3), r.getLong(4)}, AuthService.hash(code));
        if (rows.isEmpty()) throw missing();
        Object[] row = rows.getFirst();
        if (!trip.equals(row[1]) || !row[2].equals("CONFIRMED") || (long) row[3] <= now()) throw conflict();
        db.update("UPDATE bookings SET booking_state='BOARDED', ticket_hash=NULL, ticket_expires=NULL WHERE id=?", row[0]);
        audit(inspector, "BOARDED", (String) row[0]);
    }

    @Transactional
    public void addStop(String name, Double latitude, Double longitude, String actor) {
        if ((latitude == null) != (longitude == null) ||
            (latitude != null && (!Double.isFinite(latitude) || Math.abs(latitude) > 90 ||
                                  !Double.isFinite(longitude) || Math.abs(longitude) > 180)))
            throw new ResponseStatusException(BAD_REQUEST);
        String stop = id();
        db.update("INSERT INTO stops(id, name, latitude, longitude) VALUES (?, ?, ?, ?)", stop, name, latitude, longitude);
        audit(actor, "STOP_CREATED", stop);
    }

    @Transactional
    public void addTrip(String origin, String destination, long departure, long arrival, int capacity, String vehicle, String actor) {
        if (origin.equals(destination) || departure <= now() || arrival <= departure || capacity < 1 || capacity > 100) throw conflict();
        Integer count = db.queryForObject("SELECT COUNT(*) FROM stops WHERE id IN (?, ?)", Integer.class, origin, destination);
        if (count == null || count != 2) throw missing();
        String trip = id();
        db.update("INSERT INTO trips(id, origin_id, destination_id, departure, arrival, capacity, vehicle) VALUES (?, ?, ?, ?, ?, ?, ?)",
            trip, origin, destination, departure, arrival, capacity, vehicle);
        audit(actor, "TRIP_CREATED", trip);
    }

    @Transactional
    public void notice(String body, String actor) {
        String notice = id();
        db.update("INSERT INTO notices(id, body, created_at) VALUES (?, ?, ?)", notice, body, now());
        audit(actor, "NOTICE_CREATED", notice);
    }

    List<Notice> notices() {
        return db.query("SELECT id, body, created_at FROM notices ORDER BY created_at DESC LIMIT 100",
            (r, n) -> new Notice(r.getString(1), r.getString(2), r.getLong(3)));
    }

    @Transactional
    public void grant(String passenger, String observerName, long expires) {
        if (expires <= now() || expires > now() + 86400) throw conflict();
        lockActive(passenger, "PASSENGER");
        String observer = db.query("SELECT id FROM accounts WHERE username=? AND account_role='OBSERVER' AND enabled=TRUE",
            (r, n) -> r.getString(1), observerName).stream().findFirst().orElseThrow(TransitService::missing);
        lockActive(observer, "OBSERVER");
        db.update("DELETE FROM observer_grants WHERE observer_id=? AND passenger_id=?", observer, passenger);
        db.update("INSERT INTO observer_grants(observer_id, passenger_id, expires_at, revoked) VALUES (?, ?, ?, 0)", observer, passenger, expires);
        audit(passenger, "GRANT_CREATED", observer);
    }

    @Transactional
    public void revoke(String passenger, String observer) {
        db.update("UPDATE observer_grants SET revoked=1 WHERE passenger_id=? AND observer_id=?", passenger, observer);
        audit(passenger, "GRANT_REVOKED", observer);
    }

    List<Grant> grants(String passenger) {
        return db.query("SELECT a.id, a.username, g.expires_at FROM observer_grants g JOIN accounts a ON a.id=g.observer_id WHERE g.passenger_id=? AND g.revoked=0 AND g.expires_at>?",
            (r, n) -> new Grant(r.getString(1), r.getString(2), r.getLong(3)), passenger, now());
    }

    TripStatus status(String trip, AuthService.Account account) {
        String restriction;
        Object[] parameters;
        switch (account.role()) {
            case "OBSERVER" -> {
                restriction = " AND EXISTS (SELECT 1" + ACTIVE_GRANTS + "JOIN bookings b ON b.account_id=g.passenger_id " +
                    "WHERE g.observer_id=? AND g.revoked=0 AND g.expires_at>? AND b.trip_id=t.id " +
                    "AND b.booking_state IN ('CONFIRMED','BOARDED'))";
                parameters = new Object[]{trip, account.id(), now()};
            }
            case "INSPECTOR" -> {
                restriction = " AND EXISTS (SELECT 1 FROM inspector_assignments a JOIN accounts i ON i.id=a.inspector_id AND i.enabled=TRUE WHERE a.trip_id=t.id AND a.inspector_id=?)";
                parameters = new Object[]{trip, account.id()};
            }
            case "PASSENGER", "DISPATCHER" -> {
                restriction = "";
                parameters = new Object[]{trip};
            }
            default -> throw new ResponseStatusException(FORBIDDEN);
        }
        return db.query("SELECT t.arrival,v.observed_at,v.delay_seconds,v.progress,o.latitude,o.longitude,d.latitude,d.longitude " +
                "FROM trips t JOIN stops o ON o.id=t.origin_id JOIN stops d ON d.id=t.destination_id " +
                "LEFT JOIN telemetry v ON v.trip_id=t.id WHERE t.id=?" + restriction,
            (r, n) -> {
                long arrival = r.getLong(1);
                Long observed = r.getObject(2) == null ? null : r.getLong(2);
                int delay = r.getInt(3);
                boolean stale = observed == null || now() - observed > 120 || observed > now();
                Double latitude = null, longitude = null;
                if (!stale && r.getObject(4) != null && r.getObject(5) != null && r.getObject(6) != null &&
                    r.getObject(7) != null && r.getObject(8) != null) {
                    double progress = Math.max(0, Math.min(1, r.getDouble(4)));
                    latitude = r.getDouble(5) + progress * (r.getDouble(7) - r.getDouble(5));
                    longitude = r.getDouble(6) + progress * (r.getDouble(8) - r.getDouble(6));
                }
                return new TripStatus(trip, arrival, arrival + (stale ? 0 : delay), observed, stale,
                    stale ? 0 : delay, latitude, longitude);
            }, parameters).stream().findFirst().orElseThrow(TransitService::missing);
    }

    List<Observation> observations(String observer) {
        return db.query("SELECT b.account_id, b.trip_id, b.booking_state, t.observed_at" + ACTIVE_GRANTS + "JOIN bookings b ON b.account_id=g.passenger_id LEFT JOIN telemetry t ON t.trip_id=b.trip_id WHERE g.observer_id=? AND g.revoked=0 AND g.expires_at>? AND b.booking_state IN ('CONFIRMED','BOARDED')",
            (r, n) -> new Observation(r.getString(1), r.getString(2), r.getString(3), (Long) r.getObject(4)), observer, now());
    }

    @Transactional
    public void simulate(String trip, int delay, Double progress, String actor) {
        if (delay < 0 || delay > 3600 || (progress != null && (!Double.isFinite(progress) || progress < 0 || progress > 1))) throw conflict();
        Integer count = db.queryForObject("SELECT COUNT(*) FROM trips WHERE id=?", Integer.class, trip);
        if (count == null || count == 0) throw missing();
        db.update("DELETE FROM telemetry WHERE trip_id=?", trip);
        db.update("INSERT INTO telemetry(trip_id, observed_at, delay_seconds, progress) VALUES (?, ?, ?, ?)", trip, now(), delay, progress);
        audit(actor, "TELEMETRY_SIMULATED", trip);
    }

    @Transactional
    public void reroute(String trip, String destination, long arrival, String actor) {
        var rows = db.query("SELECT origin_id,departure FROM trips WHERE id=? FOR UPDATE",
            (r,n) -> new Object[]{r.getString(1),r.getLong(2)}, trip);
        if (rows.isEmpty()) throw missing();
        Object[] row = rows.getFirst();
        if (cancelled(trip)) throw conflict();
        if ((long)row[1] <= now() || arrival <= (long)row[1] || destination.equals(row[0])) throw conflict();
        if (db.queryForObject("SELECT COUNT(*) FROM stops WHERE id=?", Integer.class, destination) != 1) throw missing();
        if (db.queryForObject("SELECT COUNT(*) FROM bookings WHERE trip_id=? AND booking_state IN ('CONFIRMED','BOARDED')",
                Integer.class, trip) != 0) throw conflict();
        db.update("UPDATE trips SET destination_id=?,arrival=? WHERE id=?", destination, arrival, trip);
        db.update("DELETE FROM telemetry WHERE trip_id=?", trip);
        audit(actor, "TRIP_REROUTED", trip);
    }

    @Transactional
    public void assign(String inspector, String trip, String actor) {
        lockActive(inspector, "INSPECTOR");
        Integer tripCount = db.queryForObject("SELECT COUNT(*) FROM trips WHERE id=?", Integer.class, trip);
        if (tripCount == null || tripCount != 1 || cancelled(trip)) throw missing();
        db.update("DELETE FROM inspector_assignments WHERE inspector_id=? AND trip_id=?", inspector, trip);
        db.update("INSERT INTO inspector_assignments(inspector_id, trip_id) VALUES (?, ?)", inspector, trip);
        audit(actor, "INSPECTOR_ASSIGNED", trip);
    }

    private void audit(String actor, String event, String resource) {
        db.update("INSERT INTO audit_events(id, actor_id, event_type, resource_id, created_at) VALUES (?, ?, ?, ?, ?)",
            id(), actor, event, resource, now());
    }
}
