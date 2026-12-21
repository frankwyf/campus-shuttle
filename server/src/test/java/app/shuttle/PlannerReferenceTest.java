package app.shuttle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.assertThat;

class PlannerReferenceTest {
    private long exhaustive(String stop, String target, long time, String origin,
                            List<TransitService.Trip> trips, Set<String> visited) {
        if (stop.equals(target)) return time;
        if (!visited.add(stop)) return Long.MAX_VALUE;
        long best = Long.MAX_VALUE;
        for (var trip : trips) {
            if (trip.originId().equals(stop) && trip.departure() >= time + (stop.equals(origin) ? 0 : 120)
                && !visited.contains(trip.destinationId())) {
                best = Math.min(best, exhaustive(trip.destinationId(), target, trip.arrival(), origin, trips, visited));
            }
        }
        visited.remove(stop);
        return best;
    }

    @Test
    void agreesWithIndependentEnumerationOnSyntheticNetworks() {
        Random random = new Random(42);
        for (int sample = 0; sample < 150; sample++) {
            List<TransitService.Trip> trips = new ArrayList<>();
            for (int i = 0; i < 24; i++) {
                String from = "S" + random.nextInt(6), to = "S" + random.nextInt(6);
                long departure = random.nextInt(1800);
                if (!from.equals(to)) trips.add(new TransitService.Trip("T" + i, from, to,
                    departure, departure + 60 + random.nextInt(180), 20, "Demo"));
            }
            long expected = exhaustive("S0", "S5", 0, "S0", trips, new HashSet<>());
            long actual;
            try { actual = JourneyPlanner.solve("S0", "S5", 0, trips, List.of()).arrival(); }
            catch (ResponseStatusException noRoute) { actual = Long.MAX_VALUE; }
            assertThat(actual).as("synthetic network %s", sample).isEqualTo(expected);
            long optionArrival;
            try { optionArrival = JourneyPlanner.solveOptions("S0", "S5", 0, trips, List.of()).getFirst().journey().arrival(); }
            catch (ResponseStatusException noRoute) { optionArrival = Long.MAX_VALUE; }
            assertThat(optionArrival).as("option arrival for network %s", sample).isEqualTo(expected);
        }
    }
}
