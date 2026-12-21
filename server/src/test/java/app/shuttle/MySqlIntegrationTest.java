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
}
