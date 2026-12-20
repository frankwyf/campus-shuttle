package app.shuttle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.server.ResponseStatusException;

@EnabledIfEnvironmentVariable(named = "SHUTTLE_PLANNER_BENCHMARK", matches = "true")
class PlannerBenchmarkTest {
    @Test
    void measureSyntheticNetwork() {
        Random random = new Random(42);
        var trips = new ArrayList<TransitService.Trip>();
        for (int i = 0; i < 5000; i++) {
            String from = "S" + random.nextInt(100), to = "S" + random.nextInt(100);
            long departure = random.nextInt(7200);
            if (!from.equals(to)) trips.add(new TransitService.Trip("T" + i, from, to, departure,
                departure + 60 + random.nextInt(600), 20, "Demo"));
        }
        long[] elapsed = new long[200];
        int missed = 0;
        for (int i = -30; i < elapsed.length; i++) {
            long start = System.nanoTime();
            try { JourneyPlanner.solve("S0", "S" + (1 + Math.floorMod(i, 99)), 300, trips, java.util.List.of()); }
            catch (ResponseStatusException noRoute) { if (i >= 0) missed++; }
            if (i >= 0) elapsed[i] = System.nanoTime() - start;
        }
        Arrays.sort(elapsed);
        System.out.printf("Planner benchmark: seed=42 stops=100 trips=%d queries=%d noRoute=%d p50ms=%.3f p95ms=%.3f java=%s%n",
            trips.size(), elapsed.length, missed, elapsed[99] / 1e6, elapsed[189] / 1e6, System.getProperty("java.version"));
    }
}
