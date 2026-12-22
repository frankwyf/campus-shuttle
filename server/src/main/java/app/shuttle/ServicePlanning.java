package app.shuttle;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
class ServicePlanning {
    record Route(String id, String name, String originId, String destinationId) {}
    record Vehicle(String id, String name, int capacity) {}
    record Calendar(String id, String name, String zone, String startDate, String endDate, int weekdayMask) {}
    record Template(String id, String routeId, String vehicleId, String calendarId, String localDeparture, int durationSeconds) {}
    record Footpath(String originId, String destinationId, int seconds) {}
    private final JdbcTemplate db;

    private final RuntimeMetrics metrics;
    ServicePlanning(JdbcTemplate db, RuntimeMetrics metrics) { this.db = db; this.metrics = metrics; }
    void lockPublication() {
        metrics.measure(RuntimeMetrics.Operation.PUBLICATION_LOCK,
            () -> db.queryForObject("SELECT id FROM schedule_import_lock WHERE id=1 FOR UPDATE", Integer.class));
    }
    private static ResponseStatusException invalid() { return new ResponseStatusException(BAD_REQUEST); }
    private void audit(String actor, String type, String id) {
        db.update("INSERT INTO audit_events(id, actor_id, event_type, resource_id, created_at) VALUES (?,?,?,?,?)",
            TransitService.id(), actor, type, id, TransitService.now());
    }
    List<Route> routes() {
        return db.query("SELECT id,name,origin_id,destination_id FROM routes ORDER BY name",
            (r,n) -> new Route(r.getString(1),r.getString(2),r.getString(3),r.getString(4)));
    }
    List<Vehicle> vehicles() {
        return db.query("SELECT id,name,capacity FROM vehicles ORDER BY name",
            (r,n) -> new Vehicle(r.getString(1),r.getString(2),r.getInt(3)));
    }
    List<Calendar> calendars() {
        return db.query("SELECT id,name,zone_id,start_date,end_date,weekday_mask FROM service_calendars ORDER BY name",
            (r,n) -> new Calendar(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getInt(6)));
    }
    List<Template> templates() {
        return db.query("SELECT id,route_id,vehicle_id,calendar_id,local_departure,duration_seconds FROM trip_templates",
            (r,n) -> new Template(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getInt(6)));
    }
    @Transactional
    public Route route(String name, String origin, String destination, String actor) {
        if (origin.equals(destination) || db.queryForObject("SELECT COUNT(*) FROM stops WHERE id IN (?,?)",Integer.class,origin,destination) != 2) throw invalid();
        String id = TransitService.id();
        db.update("INSERT INTO routes(id,name,origin_id,destination_id) VALUES (?,?,?,?)",id,name,origin,destination);
        audit(actor,"ROUTE_CREATED",id);
        return new Route(id,name,origin,destination);
    }
    @Transactional
    public Vehicle vehicle(String name, int capacity, String actor) {
        if (capacity < 1 || capacity > 100) throw invalid();
        String id = TransitService.id();
        try { db.update("INSERT INTO vehicles(id,name,capacity) VALUES (?,?,?)",id,name,capacity); }
        catch (DataIntegrityViolationException duplicate) { throw TransitService.conflict(); }
        audit(actor,"VEHICLE_CREATED",id);
        return new Vehicle(id,name,capacity);
    }
    @Transactional
    public Calendar calendar(String name, String zone, String start, String end, int mask, String actor) {
        try {
            ZoneId.of(zone);
            if (LocalDate.parse(start).isAfter(LocalDate.parse(end)) || mask < 0 || mask > 127) throw invalid();
        } catch (DateTimeException bad) { throw invalid(); }
        String id = TransitService.id();
        db.update("INSERT INTO service_calendars(id,name,zone_id,start_date,end_date,weekday_mask) VALUES (?,?,?,?,?,?)",
            id,name,zone,start,end,mask);
        audit(actor,"CALENDAR_CREATED",id);
        return new Calendar(id,name,zone,start,end,mask);
    }
    @Transactional
    public void exception(String calendar, String date, boolean enabled, String actor) {
        try { LocalDate.parse(date); } catch (DateTimeException bad) { throw invalid(); }
        if (db.queryForObject("SELECT COUNT(*) FROM service_calendars WHERE id=?",Integer.class,calendar) != 1) throw TransitService.missing();
        db.update("DELETE FROM service_exceptions WHERE calendar_id=? AND service_date=?",calendar,date);
        db.update("INSERT INTO service_exceptions(calendar_id,service_date,enabled) VALUES (?,?,?)",calendar,date,enabled?1:0);
        audit(actor,"CALENDAR_EXCEPTION",calendar);
    }
    @Transactional
    public Template template(String route, String vehicle, String calendar, String time, int duration, String actor) {
        try {
            if (!time.matches("[0-9]{2}:[0-9]{2}")) throw invalid();
            LocalTime.parse(time, DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT));
        } catch (DateTimeException bad) { throw invalid(); }
        if (duration < 60 || duration > 86400 ||
            db.queryForObject("SELECT COUNT(*) FROM routes WHERE id=?",Integer.class,route) != 1 ||
            db.queryForObject("SELECT COUNT(*) FROM vehicles WHERE id=?",Integer.class,vehicle) != 1 ||
            db.queryForObject("SELECT COUNT(*) FROM service_calendars WHERE id=?",Integer.class,calendar) != 1) throw invalid();
        String id = TransitService.id();
        db.update("INSERT INTO trip_templates(id,route_id,vehicle_id,calendar_id,local_departure,duration_seconds) VALUES (?,?,?,?,?,?)",
            id,route,vehicle,calendar,time,duration);
        audit(actor,"TEMPLATE_CREATED",id);
        return new Template(id,route,vehicle,calendar,time,duration);
    }
    static boolean active(LocalDate date, LocalDate start, LocalDate end, int mask, Boolean exception) {
        return exception != null ? exception : !date.isBefore(start) && !date.isAfter(end) &&
            (mask & (1 << (date.getDayOfWeek().getValue()-1))) != 0;
    }
    // A slot is route + vehicle + calendar + local departure + service date.
    // Different vehicles or routes may legitimately depart at the same time.
    static long departure(LocalDate date, String time, String zoneId) {
        try {
            var local = date.atTime(LocalTime.parse(time));
            var offsets = ZoneId.of(zoneId).getRules().getValidOffsets(local);
            if (offsets.size() != 1) throw invalid();
            long instant = local.toEpochSecond(offsets.getFirst());
            if (instant <= TransitService.now()) throw invalid();
            return instant;
        } catch (DateTimeException bad) { throw invalid(); }
    }

    int occupied(String route, String vehicle, String calendar, String time, String date) {
        return db.queryForObject("SELECT COUNT(*) FROM trips t JOIN trip_templates s ON s.id=t.template_id WHERE s.route_id=? AND s.vehicle_id=? AND s.calendar_id=? AND s.local_departure=? AND t.service_date=?",
            Integer.class, route, vehicle, calendar, time, date);
    }
    @Transactional
    public int publish(String templateId, String dateText, String actor) {
        lockPublication();
        LocalDate date;
        try { date = LocalDate.parse(dateText); } catch (DateTimeException bad) { throw invalid(); }
        var rows = db.query("SELECT r.origin_id,r.destination_id,v.name,v.capacity,c.id,c.zone_id,c.start_date,c.end_date,c.weekday_mask,t.local_departure,t.duration_seconds,t.route_id,t.vehicle_id FROM trip_templates t JOIN routes r ON r.id=t.route_id JOIN vehicles v ON v.id=t.vehicle_id JOIN service_calendars c ON c.id=t.calendar_id WHERE t.id=? FOR UPDATE",
            (r,n) -> new Object[]{r.getString(1),r.getString(2),r.getString(3),r.getInt(4),r.getString(5),r.getString(6),r.getString(7),r.getString(8),r.getInt(9),r.getString(10),r.getInt(11),r.getString(12),r.getString(13)}, templateId);
        if (rows.isEmpty()) throw TransitService.missing();
        Object[] row = rows.getFirst();
        var exceptions = db.query("SELECT enabled FROM service_exceptions WHERE calendar_id=? AND service_date=?",
            (r,n) -> r.getInt(1)==1, row[4], dateText);
        if (!active(date,LocalDate.parse((String)row[6]),LocalDate.parse((String)row[7]),(int)row[8],
            exceptions.isEmpty()?null:exceptions.getFirst())) return 0;
        var existing = db.query("SELECT t.arrival-t.departure FROM trips t JOIN trip_templates s ON s.id=t.template_id WHERE s.route_id=? AND s.vehicle_id=? AND s.calendar_id=? AND s.local_departure=? AND t.service_date=?",
            (r,n) -> r.getLong(1), row[11], row[12], row[4], row[9], dateText);
        if (!existing.isEmpty()) {
            if (existing.getFirst() != (int)row[10]) throw TransitService.conflict();
            return 0;
        }
        long departure = departure(date, (String)row[9], (String)row[5]);
        String id = TransitService.id();
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle,template_id,service_date) VALUES (?,?,?,?,?,?,?,?,?)",
            id,row[0],row[1],departure,departure+(int)row[10],row[3],row[2],templateId,dateText);
        audit(actor,"SERVICE_PUBLISHED",id);
        return 1;
    }
    @Transactional
    public void footpath(String origin, String destination, int seconds, String actor) {
        if (origin.equals(destination) || seconds < 1 || seconds > 86400 ||
            db.queryForObject("SELECT COUNT(*) FROM stops WHERE id IN (?,?)",Integer.class,origin,destination) != 2) throw invalid();
        db.update("DELETE FROM footpaths WHERE origin_id=? AND destination_id=?",origin,destination);
        db.update("INSERT INTO footpaths(origin_id,destination_id,seconds) VALUES (?,?,?)",origin,destination,seconds);
        audit(actor,"FOOTPATH_UPDATED",origin);
    }
}
