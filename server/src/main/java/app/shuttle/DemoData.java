package app.shuttle;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("demo")
class DemoData implements CommandLineRunner {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final String password;

    DemoData(JdbcTemplate db, PasswordEncoder passwords, @Value("${SHUTTLE_DEMO_PASSWORD:}") String password) {
        this.db = db;
        this.passwords = passwords;
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if (password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Set SHUTTLE_DEMO_PASSWORD to 12–72 UTF-8 bytes for the local demo");
        }
        if (db.queryForObject("SELECT COUNT(*) FROM accounts", Integer.class) > 0) return;
        String hash = passwords.encode(password);
        for (String role : new String[] {"PASSENGER", "OBSERVER", "DISPATCHER", "INSPECTOR"}) {
            String name = role.toLowerCase(java.util.Locale.ROOT);
            db.update("INSERT INTO accounts(id, username, password_hash, account_role) VALUES (?, ?, ?, ?)", name, name, hash, role);
        }
        db.update("INSERT INTO stops(id, name) VALUES ('north', 'North Gate'), ('library', 'Library'), ('south', 'South Hall')");
        db.update("UPDATE stops SET latitude=0.001, longitude=0.001 WHERE id='north'");
        db.update("UPDATE stops SET latitude=0.003, longitude=0.004 WHERE id='library'");
        db.update("UPDATE stops SET latitude=0.002, longitude=0.008 WHERE id='south'");
        db.update("INSERT INTO stop_aliases(stop_id,language,alias) VALUES ('north','zh-CN','北门'),('south','zh-CN','南厅'),('library','zh-CN','图书馆'),('north','ja','北門'),('south','ja','南ホール'),('library','ja','図書館')");
        long start = TransitService.now() + 1800;
        db.update("INSERT INTO trips(id, origin_id, destination_id, departure, arrival, capacity, vehicle) VALUES ('trip-1','north','library',?,?,20,'Demo shuttle A')", start, start + 600);
        db.update("INSERT INTO trips(id, origin_id, destination_id, departure, arrival, capacity, vehicle) VALUES ('trip-2','library','south',?,?,20,'Demo shuttle B')", start + 780, start + 1380);
        db.update("INSERT INTO trips(id, origin_id, destination_id, departure, arrival, capacity, vehicle) VALUES ('trip-3','north','south',?,?,20,'Demo shuttle C')", start + 300, start + 1800);
        db.update("INSERT INTO inspector_assignments(inspector_id, trip_id) VALUES ('inspector','trip-1'),('inspector','trip-2'),('inspector','trip-3')");
        db.update("INSERT INTO observer_grants(observer_id, passenger_id, expires_at, revoked) VALUES ('observer','passenger',?,0)", start + 86400);
        db.update("INSERT INTO footpaths(origin_id, destination_id, seconds) VALUES ('library','south',1800),('south','library',1800)");
        db.update("INSERT INTO notices(id, body, created_at) VALUES ('demo-notice','Demo service is operating on the published timetable.',?)", TransitService.now());
        db.update("INSERT INTO telemetry(trip_id, observed_at, delay_seconds, progress) VALUES ('trip-1',?,0,0.25)", TransitService.now());
    }
}
