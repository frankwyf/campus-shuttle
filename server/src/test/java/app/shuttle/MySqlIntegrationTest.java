package app.shuttle;

import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.assertj.core.api.Assertions.assertThat;

// Run only against a disposable database.
@EnabledIfEnvironmentVariable(named = "SHUTTLE_MYSQL_TEST", matches = "true")
@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=ci-demo-password"})
class MySqlIntegrationTest {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("SHUTTLE_MYSQL_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("SHUTTLE_MYSQL_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("SHUTTLE_MYSQL_PASSWORD"));
    }

    @Autowired TransitService transit;
    @Autowired ServicePlanning planning;
    @Autowired IncidentService incidents;
    @Autowired ScheduleImport imports;
    @Autowired AuthService auth;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;

    @Test
    void mysqlMigrationsAndTransactionalLifecycle() {
        var booking = transit.book("passenger", "trip-1", 1, "mysql-book");
        assertThat(transit.book("passenger", "trip-1", 1, "mysql-book")).isEqualTo(booking);
        var issue = incidents.report("passenger", "trip-1", "SERVICE_ISSUE", "mysql-issue");
        incidents.acknowledge(issue.id(), "dispatcher");
        var ticket = transit.ticket("passenger", booking.id());
        transit.board("inspector", "trip-1", ticket.code());
        assertThat(transit.status("trip-1", new AuthService.Account("dispatcher", "dispatcher", "DISPATCHER")).latitude()).isNotNull();

        var route = planning.route("CI route", "north", "south", "dispatcher");
        var vehicle = planning.vehicle("CI vehicle", 20, "dispatcher");
        String date = LocalDate.now(ZoneOffset.UTC).plusDays(3).toString();
        var calendar = planning.calendar("CI calendar", "UTC", date, date, 127, "dispatcher");
        var template = planning.template(route.id(), vehicle.id(), calendar.id(), "12:00", 600, "dispatcher");
        assertThat(planning.publish(template.id(), date, "dispatcher")).isEqualTo(1);
        assertThat(planning.publish(template.id(), date, "dispatcher")).isZero();
    }
    @Test
    void concurrentPublicationAndCancellationOnMySql() throws Exception {
        var route = planning.route("Concurrent route", "north", "south", "dispatcher");
        var vehicle = planning.vehicle("Concurrent vehicle", 12, "dispatcher");
        String date = LocalDate.now(ZoneOffset.UTC).plusDays(5).toString();
        var calendar = planning.calendar("Concurrent calendar", "UTC", date, date, 127, "dispatcher");
        String csv = "route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date\n" +
            route.id() + "," + vehicle.id() + "," + calendar.id() + ",12:00,600," + date;
        String digest = imports.preview(csv).digest();
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> imports.confirm(csv, digest, "dispatcher").created());
            var b = pool.submit(() -> imports.confirm(csv, digest, "dispatcher").created());
            assertThat(a.get() + b.get()).isEqualTo(1);
        }
        var template = planning.template(route.id(), vehicle.id(), calendar.id(), "12:00", 600, "dispatcher");
        assertThat(planning.publish(template.id(), date, "dispatcher")).isZero();
        String trip = db.queryForObject("SELECT t.id FROM trips t JOIN trip_templates s ON s.id=t.template_id WHERE s.route_id=?", String.class, route.id());
        var booking = transit.book("passenger", trip, 1, "mysql-cancel-booking");
        String ticket = transit.ticket("passenger", booking.id()).code();
        transit.assign("inspector", trip, "dispatcher");
        transit.cancelTrip(trip, "Synthetic disruption", "dispatcher");
        assertThat(transit.availability(trip).state()).isEqualTo("CANCELLED");
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> transit.board("inspector", trip, ticket));
        assertThat(transit.bookings("passenger")).filteredOn(b -> b.id().equals(booking.id()))
            .singleElement().extracting(TransitService.Booking::state).isEqualTo("CANCELLED");
    }

    @Test
    void mysqlSessionCleanupIsBounded() {
        var rows = new java.util.ArrayList<Object[]>();
        for (int i = 0; i < 101; i++)
            rows.add(new Object[]{AuthService.hash("mysql-expired-" + i), "passenger", 1L});
        db.batchUpdate("INSERT INTO sessions(token_hash,account_id,expires_at) VALUES (?,?,?)", rows);
        auth.login("passenger", "ci-demo-password", "synthetic-cleanup-1");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM sessions WHERE expires_at=1", Integer.class)).isEqualTo(1);
        auth.login("passenger", "ci-demo-password", "synthetic-cleanup-2");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM sessions WHERE expires_at=1", Integer.class)).isZero();
    }

    @Autowired AccountService accounts;

    @Test
    void mysqlDisabledPassengerLosesSharingAndFutureSeat() {
        var passenger = accounts.create("mysql-lifecycle-" + java.util.UUID.randomUUID(), "synthetic-test-password", "PASSENGER", "dispatcher");
        var observer = accounts.create("mysql-observer-" + java.util.UUID.randomUUID(), "synthetic-test-password", "OBSERVER", "dispatcher");
        String trip = TransitService.id();
        long departure = TransitService.now() + 3600;
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES (?,?,?,?,?,?,?)",
            trip, "north", "south", departure, departure+600, 5, "Synthetic");
        transit.book(passenger.id(), trip, 1, TransitService.id());
        transit.grant(passenger.id(), observer.username(), TransitService.now()+600);
        assertThat(transit.observations(observer.id())).isNotEmpty();
        accounts.disable(passenger.id(), "dispatcher");
        assertThat(transit.observations(observer.id())).isEmpty();
        assertThat(transit.availability(trip).availableSeats()).isEqualTo(5);
    }

}
