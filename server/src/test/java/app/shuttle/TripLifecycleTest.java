package app.shuttle;

import java.time.*;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:integration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class TripLifecycleTest {
    @Autowired TransitService transit;
    @Autowired ServicePlanning planning;
    @Autowired ScheduleImport imports;
    @Autowired JourneyPlanner planner;
    @Autowired JdbcTemplate db;

    @Test
    void rejectsBothKindsOfDaylightSavingTransition() {
        var rules = ZoneId.of("America/New_York").getRules();
        var gap = rules.nextTransition(Instant.parse("2035-01-01T00:00:00Z"));
        var overlap = rules.nextTransition(gap.getInstant());
        var missing = gap.getDateTimeBefore().plusMinutes(15);
        var repeated = overlap.getDateTimeAfter().plusMinutes(15);
        for (var local : new LocalDateTime[]{missing, repeated}) {
            assertThatThrownBy(() -> ServicePlanning.departure(local.toLocalDate(),
                local.toLocalTime().toString(), "America/New_York")).isInstanceOf(ResponseStatusException.class);
        }
        assertThat(ServicePlanning.departure(LocalDate.parse("2035-01-01"), "12:00", "America/New_York")).isPositive();
    }

    @Test
    void publishingAcrossEntrypointsUsesTheSameSlot() {
        String date = LocalDate.now(ZoneOffset.UTC).plusDays(5).toString();
        var route = planning.route("Lifecycle route", "north", "south", "dispatcher");
        var vehicle = planning.vehicle("Lifecycle " + UUID.randomUUID(), 12, "dispatcher");
        var calendar = planning.calendar("Lifecycle calendar", "UTC", date, date, 127, "dispatcher");
        var template = planning.template(route.id(), vehicle.id(), calendar.id(), "14:00", 600, "dispatcher");
        var duplicate = planning.template(route.id(), vehicle.id(), calendar.id(), "14:00", 700, "dispatcher");
        assertThat(planning.publish(template.id(), date, "dispatcher")).isEqualTo(1);
        assertThatThrownBy(() -> planning.publish(duplicate.id(), date, "dispatcher")).isInstanceOf(ResponseStatusException.class);
        String csv = "route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date\n" +
            route.id()+","+vehicle.id()+","+calendar.id()+",14:00,700,"+date;
        assertThat(imports.preview(csv).issues()).hasSize(1);
    }

    @Test
    void cancellationPreservesBoardedAndRevokesConfirmedTickets() throws Exception {
        String trip = TransitService.id();
        long departure = TransitService.now() + 3600;
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES (?,?,?,?,?,?,?)",
            trip, "north", "south", departure, departure+600, 5, "Synthetic");
        transit.assign("inspector", trip, "dispatcher");
        var boarded = transit.book("passenger", trip, 1, TransitService.id());
        transit.board("inspector", trip, transit.ticket("passenger", boarded.id()).code());
        var confirmed = transit.book("passenger", trip, 2, TransitService.id());
        String code = transit.ticket("passenger", confirmed.id()).code();
        try (var workers = Executors.newFixedThreadPool(2)) {
            var cancel = workers.submit(() -> transit.cancelTrip(trip, "Synthetic disruption", "dispatcher"));
            var book = workers.submit(() -> {
                try { transit.book("passenger", trip, 3, TransitService.id()); }
                catch (ResponseStatusException expected) { }
            });
            cancel.get(); book.get();
        }
        transit.cancelTrip(trip, "Retry", "dispatcher");
        assertThat(transit.bookings("passenger")).filteredOn(b -> b.id().equals(boarded.id())).singleElement()
            .extracting(TransitService.Booking::state).isEqualTo("BOARDED");
        assertThat(transit.bookings("passenger")).filteredOn(b -> b.tripId().equals(trip) && !b.id().equals(boarded.id()))
            .allMatch(b -> b.state().equals("CANCELLED"));
        assertThatThrownBy(() -> transit.board("inspector", trip, code)).isInstanceOf(ResponseStatusException.class);
        assertThat(transit.availability(trip).state()).isEqualTo("CANCELLED");
        assertThat(transit.trips(departure-1, departure+1)).noneMatch(t -> t.id().equals(trip));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM seat_claims WHERE trip_id=?", Integer.class, trip)).isEqualTo(1);
    }
}
