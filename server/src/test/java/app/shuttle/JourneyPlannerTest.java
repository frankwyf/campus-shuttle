package app.shuttle;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JourneyPlannerTest {
    @Test
    void offersFastestAndFewestTransfersWithStableTies() {
        var trips = List.of(
            new TransitService.Trip("a", "A", "B", 100, 200, 10, "A"),
            new TransitService.Trip("b", "B", "C", 320, 400, 10, "B"),
            new TransitService.Trip("direct-z", "A", "C", 110, 500, 10, "D"),
            new TransitService.Trip("direct-a", "A", "C", 110, 500, 10, "D"));
        var options = JourneyPlanner.solveOptions("A", "C", 90, trips, List.of());
        assertThat(options.get(0).objective()).isEqualTo("EARLIEST_ARRIVAL");
        assertThat(options.get(0).journey().arrival()).isEqualTo(400);
        assertThat(options.get(0).transfers()).isEqualTo(1);
        assertThat(options.get(1).objective()).isEqualTo("FEWEST_TRANSFERS");
        assertThat(options.get(1).transfers()).isZero();
        assertThat(options.get(1).journey().legs()).extracting(JourneyPlanner.Leg::tripId).containsExactly("direct-a");
        assertThat(JourneyPlanner.solveOptions("A", "C", 90, trips.reversed(), List.of())).isEqualTo(options);
    }

    @Test
    void optionsIncludeWalkingAndRejectUnreachableStops() {
        var paths = List.of(new JourneyPlanner.Footpath("A", "B", 60));
        var options = JourneyPlanner.solveOptions("A", "B", 100, List.of(), paths);
        assertThat(options.getFirst().journey().arrival()).isEqualTo(160);
        assertThat(options.getFirst().journey().legs().getFirst().tripId()).isNull();
        assertThatThrownBy(() -> JourneyPlanner.solveOptions("A", "C", 100, List.of(), paths))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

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
    @Test
    void overnightTransferAndWalkingRespectConnectionTime() {
        long midnight = 86400;
        var trips = List.of(
            new TransitService.Trip("late", "A", "B", midnight - 120, midnight + 60, 10, "Synthetic"),
            new TransitService.Trip("missed", "C", "D", midnight + 150, midnight + 250, 10, "Synthetic"),
            new TransitService.Trip("next", "C", "D", midnight + 240, midnight + 400, 10, "Synthetic"));
        var paths = List.of(new JourneyPlanner.Footpath("B", "C", 60));
        var result = JourneyPlanner.solveOptions("A", "D", midnight - 180, trips, paths).getFirst().journey();
        assertThat(result.legs()).extracting(JourneyPlanner.Leg::tripId).containsExactly("late", null, "next");
        assertThat(result.arrival()).isEqualTo(midnight + 400);
    }

}
