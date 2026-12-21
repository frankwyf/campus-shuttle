package app.shuttle;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
class ScheduleImport {
    record Issue(int line, String message) {}
    record Preview(String digest, int rows, List<Issue> issues) {}
    record Result(String digest, int rows, int created) {}
    private record Row(int line, String route, String vehicle, String calendar, String time, int duration, String date) {
        String digest() { return AuthService.hash(String.join(",", route, vehicle, calendar, time, "" + duration, date)); }
    }
    private record Parsed(String digest, List<Row> rows, List<Issue> issues) {}
    private static final String HEADER = "route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date";
    private final JdbcTemplate db;
    private final ServicePlanning planning;
    ScheduleImport(JdbcTemplate db, ServicePlanning planning) { this.db = db; this.planning = planning; }

    private Parsed parse(String csv) {
        if (csv.getBytes(StandardCharsets.UTF_8).length > 131072) throw new ResponseStatusException(BAD_REQUEST);
        String normalized = csv.replace("\r\n", "\n").strip();
        String[] lines = normalized.split("\n", -1);
        var rows = new ArrayList<Row>();
        var issues = new ArrayList<Issue>();
        if (lines.length < 2 || lines.length > 501 || !lines[0].equals(HEADER))
            return new Parsed(AuthService.hash(normalized), rows, List.of(new Issue(1, "Invalid header or row count")));
        var seen = new HashSet<String>();
        var slots = new HashSet<String>();
        for (int i = 1; i < lines.length; i++) {
            try {
                String[] f = lines[i].split(",", -1);
                if (f.length != 6 || !f[0].matches("[a-zA-Z0-9_-]{1,36}") ||
                    !f[1].matches("[a-zA-Z0-9_-]{1,36}") || !f[2].matches("[a-zA-Z0-9_-]{1,36}") ||
                    !f[3].matches("[0-9]{2}:[0-9]{2}") || !f[4].matches("[0-9]{1,5}") ||
                    !f[5].matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException();
                LocalTime.parse(f[3]); LocalDate.parse(f[5]);
                int duration = Integer.parseInt(f[4]);
                if (duration < 60 || duration > 86400) throw new IllegalArgumentException();
                var row = new Row(i + 1, f[0], f[1], f[2], f[3], duration, f[5]);
                if (!seen.add(row.digest()) || !slots.add(String.join(",", row.route(), row.vehicle(), row.calendar(), row.time(), row.date())))
                    throw new IllegalArgumentException();
                rows.add(row);
            } catch (RuntimeException invalid) { issues.add(new Issue(i + 1, "Invalid or duplicate row")); }
        }
        return new Parsed(AuthService.hash(normalized), rows, issues);
    }

    private List<Issue> validate(Parsed parsed) {
        var issues = new ArrayList<>(parsed.issues());
        for (var row : parsed.rows()) {
            var calendar = db.query("SELECT c.zone_id,c.start_date,c.end_date,c.weekday_mask FROM service_calendars c WHERE c.id=?",
                (r,n) -> new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4)}, row.calendar());
            boolean route = db.queryForObject("SELECT COUNT(*) FROM routes WHERE id=?", Integer.class, row.route()) == 1;
            boolean vehicle = db.queryForObject("SELECT COUNT(*) FROM vehicles WHERE id=?", Integer.class, row.vehicle()) == 1;
            if (!route || !vehicle || calendar.isEmpty()) {
                issues.add(new Issue(row.line(), "Unknown route, vehicle or calendar")); continue;
            }
            if (db.queryForObject("SELECT COUNT(*) FROM schedule_import_rows WHERE digest=?", Integer.class, row.digest()) > 0) continue;
            int occupied = db.queryForObject("SELECT COUNT(*) FROM trips t JOIN trip_templates s ON s.id=t.template_id WHERE s.route_id=? AND s.vehicle_id=? AND s.calendar_id=? AND s.local_departure=? AND t.service_date=?",
                Integer.class, row.route(), row.vehicle(), row.calendar(), row.time(), row.date());
            if (occupied > 0) {
                issues.add(new Issue(row.line(), "Published service already occupies this slot")); continue;
            }
            var c = calendar.getFirst();
            var exceptions = db.query("SELECT enabled FROM service_exceptions WHERE calendar_id=? AND service_date=?",
                (r,n) -> r.getInt(1) == 1, row.calendar(), row.date());
            var date = LocalDate.parse(row.date());
            boolean active = ServicePlanning.active(date, LocalDate.parse(c[1]), LocalDate.parse(c[2]),
                Integer.parseInt(c[3]), exceptions.isEmpty() ? null : exceptions.getFirst());
            var local = date.atTime(LocalTime.parse(row.time()));
            var offsets = ZoneId.of(c[0]).getRules().getValidOffsets(local);
            if (!active || offsets.size() != 1 || local.toEpochSecond(offsets.getFirst()) <= TransitService.now())
                issues.add(new Issue(row.line(), "Inactive, past or ambiguous service time"));
        }
        return issues;
    }

    public Preview preview(String csv) {
        var parsed = parse(csv);
        return new Preview(parsed.digest(), parsed.rows().size(), validate(parsed));
    }

    @Transactional
    public Result confirm(String csv, String digest, String actor) {
        var parsed = parse(csv);
        if (!parsed.digest().equals(digest)) throw new ResponseStatusException(BAD_REQUEST);
        db.queryForObject("SELECT id FROM schedule_import_lock WHERE id=1 FOR UPDATE", Integer.class);
        var batches = db.query("SELECT row_count FROM schedule_import_batches WHERE digest=?",
            (r,n) -> r.getInt(1), digest);
        if (!batches.isEmpty()) return new Result(digest, batches.getFirst(), 0);
        if (!validate(parsed).isEmpty()) throw new ResponseStatusException(BAD_REQUEST);
        int created = 0;
        for (var row : parsed.rows()) {
            if (db.queryForObject("SELECT COUNT(*) FROM schedule_import_rows WHERE digest=?", Integer.class, row.digest()) > 0) continue;
            var template = planning.template(row.route(), row.vehicle(), row.calendar(), row.time(), row.duration(), actor);
            if (planning.publish(template.id(), row.date(), actor) != 1) throw TransitService.conflict();
            String trip = db.queryForObject("SELECT id FROM trips WHERE template_id=? AND service_date=?",
                String.class, template.id(), row.date());
            db.update("INSERT INTO schedule_import_rows(digest,trip_id) VALUES (?,?)", row.digest(), trip);
            created++;
        }
        db.update("INSERT INTO schedule_import_batches(digest,row_count,actor_id,created_at) VALUES (?,?,?,?)",
            digest, parsed.rows().size(), actor, TransitService.now());
        return new Result(digest, parsed.rows().size(), created);
    }
}
