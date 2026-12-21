package app.shuttle;

import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:imports;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class ScheduleImportTest {
    @Autowired ServicePlanning planning;
    @Autowired ScheduleImport imports;
    @Autowired JourneyPlanner planner;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;

    @Test
    void previewConfirmRetryAndRejectConflictsAtomically() {
        var date = LocalDate.now(ZoneOffset.UTC).plusDays(4).toString();
        var route = planning.route("Import route", "north", "south", "dispatcher");
        var vehicle = planning.vehicle("Import vehicle", 20, "dispatcher");
        var calendar = planning.calendar("Import calendar", "UTC", date, date, 127, "dispatcher");
        String header = "route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date\n";
        String prefix = route.id() + "," + vehicle.id() + "," + calendar.id() + ",";
        String csv = header + prefix + "12:00,600," + date;
        var preview = imports.preview(csv);
        assertThat(preview.issues()).isEmpty();
        assertThat(imports.confirm(csv, preview.digest(), "dispatcher").created()).isEqualTo(1);
        assertThat(imports.confirm(csv, preview.digest(), "dispatcher").created()).isZero();
        String conflict = header + prefix + "13:00,600," + date + "\n" + prefix + "12:00,700," + date;
        var bad = imports.preview(conflict);
        assertThat(bad.issues()).hasSize(1);
        assertThatThrownBy(() -> imports.confirm(conflict, bad.digest(), "dispatcher")).isInstanceOf(ResponseStatusException.class);
        String valid = header + prefix + "13:00,600," + date;
        assertThat(imports.confirm(valid, imports.preview(valid).digest(), "dispatcher").created()).isEqualTo(1);
        assertThatThrownBy(() -> imports.confirm(valid, "wrong", "dispatcher")).isInstanceOf(ResponseStatusException.class);
        assertThat(imports.preview(header + "bad,row").issues()).isNotEmpty();
    }
    @Test
    void oversizedNetworkFailsExplicitly() {
        long departure = TransitService.now() + 10000;
        var rows = new java.util.ArrayList<Object[]>();
        for (int i = 0; i < 20001; i++) rows.add(new Object[]{"budget-" + i, "north", "south", departure, departure + 600});
        db.batchUpdate("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES (?,?,?,?,?,20,'Synthetic')", rows);
        try {
            assertThatThrownBy(() -> planner.options("north", "south", departure))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(503));
        } finally {
            db.update("DELETE FROM trips WHERE id LIKE 'budget-%'");
        }
    }

}
