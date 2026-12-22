package app.shuttle;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:rebooking;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class RebookingTest {
    @Autowired TransitService transit;
    @Autowired JourneyPlanner planner;
    @Autowired AssistantService assistant;
    @Autowired JdbcTemplate db;

    private void trip(String id, String origin, String destination, long departure, int seats) {
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES (?,?,?,?,?,?,?)",
            id, origin, destination, departure, departure+600, seats, "Synthetic");
    }

    @Test
    void cancelledPassengerCanReplanAndConfirmWithoutHoldingSeats() {
        String origin = TransitService.id(), destination = TransitService.id();
        db.update("INSERT INTO stops(id,name) VALUES (?,?)", origin, "Synthetic origin");
        db.update("INSERT INTO stops(id,name) VALUES (?,?)", destination, "Synthetic destination");
        long departure = TransitService.now()+3600;
        String original = TransitService.id(), replacement = TransitService.id();
        trip(original, origin, destination, departure, 2);
        trip(replacement, origin, destination, departure+86400, 1);
        var booking = transit.book("passenger", original, 1, TransitService.id());
        String oldTicket = transit.ticket("passenger", booking.id()).code();
        transit.cancelTrip(original, "restricted note", "WEATHER", "dispatcher");
        assertThatThrownBy(() -> transit.disruption("observer", booking.id())).isInstanceOf(ResponseStatusException.class);
        var disruption = transit.disruption("passenger", booking.id());
        assertThat(disruption.reason()).isEqualTo("Weather disruption");
        var question = new AssistantService.Question("Find replacement", true, "en", null, null, null, null, booking.id());
        var answer = assistant.answer(question, "passenger");
        assertThat(answer.resolution().intent()).isEqualTo("rebook");
        assertThat(answer.sources()).extracting(TransitService.Trip::id).containsExactly(replacement);
        assertThatThrownBy(() -> assistant.answer(question, "observer")).isInstanceOf(ResponseStatusException.class);
        var options = planner.alternatives(disruption);
        assertThat(options.getFirst().journey().legs()).anyMatch(l -> replacement.equals(l.tripId()));
        assertThat(transit.availability(replacement).seats()).containsExactly(1);
        var next = transit.book("passenger", replacement, 1, "replacement-key");
        assertThat(transit.book("passenger", replacement, 1, "replacement-key")).isEqualTo(next);
        assertThat(planner.alternatives(disruption)).isEmpty();
        assertThatThrownBy(() -> transit.book("passenger", replacement, 1, TransitService.id())).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> transit.board("inspector", original, oldTicket)).isInstanceOf(ResponseStatusException.class);
        transit.assign("inspector", replacement, "dispatcher");
        transit.board("inspector", replacement, transit.ticket("passenger", next.id()).code());
        assertThat(transit.bookings("passenger")).filteredOn(b -> b.id().equals(next.id()))
            .singleElement().extracting(TransitService.Booking::state).isEqualTo("BOARDED");
    }

    @Test
    void passengerCancellationDoesNotBecomeATripDisruption() {
        String id = TransitService.id();
        trip(id, "north", "south", TransitService.now()+3600, 2);
        var booking = transit.book("passenger", id, 1, TransitService.id());
        transit.cancel("passenger", booking.id());
        transit.cancelTrip(id, "synthetic", "dispatcher");
        assertThatThrownBy(() -> transit.disruption("passenger", booking.id())).isInstanceOf(ResponseStatusException.class);
    }
}
