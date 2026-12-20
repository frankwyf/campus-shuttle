package app.shuttle;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JourneyPlannerTest {
    @Test
    void choosesEarliestArrivalIncludingTransferTime() {
        var trips = List.of(
            new TransitService.Trip("a", "A", "B", 100, 200, 10, "A"),
            new TransitService.Trip("missed", "B", "C", 250, 300, 10, "B"),
            new TransitService.Trip("transfer", "B", "C", 320, 400, 10, "C"),
            new TransitService.Trip("direct", "A", "C", 110, 500, 10, "D"));
        var result = JourneyPlanner.solve("A", "C", 90, trips, List.of());
        assertThat(result.arrival()).isEqualTo(400);
        assertThat(result.legs()).extracting(JourneyPlanner.Leg::tripId).containsExactly("a", "transfer");
    }

    @Test
    void walkingAndNoService() {
        var paths = List.of(new JourneyPlanner.Footpath("A", "B", 60));
        assertThat(JourneyPlanner.solve("A", "B", 100, List.of(), paths).arrival()).isEqualTo(160);
        assertThatThrownBy(() -> JourneyPlanner.solve("A", "C", 100, List.of(), paths))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
}
