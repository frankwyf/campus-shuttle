package app.shuttle;

import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
class IncidentService {
    record Incident(String id, String tripId, String category, String state, long createdAt, Long acknowledgedAt) {}
    private final JdbcTemplate db;
    IncidentService(JdbcTemplate db) { this.db = db; }

    private List<Incident> query(String where, Object... args) {
        return db.query("SELECT id,trip_id,category,incident_state,created_at,acknowledged_at FROM incidents " +
            where + " ORDER BY created_at DESC LIMIT 100",
            (r,n) -> new Incident(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getLong(5),
                r.getObject(6)==null?null:r.getLong(6)), args);
    }
    List<Incident> mine(String account) { return query("WHERE reporter_id=?",account); }
    List<Incident> all() { return query(""); }

    @Transactional
    public Incident report(String account, String trip, String category, String key) {
        if (!List.of("SERVICE_ISSUE","SAFETY_CONCERN","OTHER").contains(category)) throw new ResponseStatusException(BAD_REQUEST);
        var previous = query("WHERE reporter_id=? AND request_key=?",account,key);
        if (!previous.isEmpty()) {
            Incident i = previous.getFirst();
            if (!i.tripId().equals(trip) || !i.category().equals(category)) throw TransitService.conflict();
            return i;
        }
        if (db.queryForObject("SELECT COUNT(*) FROM bookings WHERE account_id=? AND trip_id=? AND booking_state IN ('CONFIRMED','BOARDED')",
                Integer.class,account,trip) == 0) throw TransitService.missing();
        String id = TransitService.id();
        long now = TransitService.now();
        try {
            db.update("INSERT INTO incidents(id,reporter_id,trip_id,category,request_key,incident_state,created_at) VALUES (?,?,?,?,?,'OPEN',?)",
                id,account,trip,category,key,now);
        } catch (DataIntegrityViolationException duplicate) { throw TransitService.conflict(); }
        audit(account,"INCIDENT_REPORTED",id);
        return new Incident(id,trip,category,"OPEN",now,null);
    }
    @Transactional
    public void acknowledge(String id, String actor) {
        var rows = db.query("SELECT incident_state FROM incidents WHERE id=? FOR UPDATE",(r,n)->r.getString(1),id);
        if (rows.isEmpty()) throw TransitService.missing();
        if (rows.getFirst().equals("ACKNOWLEDGED")) return;
        db.update("UPDATE incidents SET incident_state='ACKNOWLEDGED',acknowledged_at=? WHERE id=?",TransitService.now(),id);
        audit(actor,"INCIDENT_ACKNOWLEDGED",id);
    }
    private void audit(String actor, String event, String id) {
        db.update("INSERT INTO audit_events(id,actor_id,event_type,resource_id,created_at) VALUES (?,?,?,?,?)",
            TransitService.id(),actor,event,id,TransitService.now());
    }
}
