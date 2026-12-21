package app.shuttle;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
        for (boolean dual : new boolean[]{false, true}) {
            long[] elapsed = new long[100], allocation = new long[100];
            var bean = ManagementFactory.getThreadMXBean();
            var memory = bean instanceof com.sun.management.ThreadMXBean b && b.isThreadAllocatedMemorySupported() ? b : null;
            int missed = 0;
            for (int i = -20; i < elapsed.length; i++) {
                long bytes = memory == null ? 0 : memory.getCurrentThreadAllocatedBytes();
                long start = System.nanoTime();
                try {
                    String dest = "S" + (1 + Math.floorMod(i, 99));
                    if (dual) JourneyPlanner.solveOptions("S0", dest, 300, trips, List.of());
                    else JourneyPlanner.solve("S0", dest, 300, trips, List.of());
                } catch (ResponseStatusException noRoute) { if (i >= 0) missed++; }
                if (i >= 0) {
                    elapsed[i] = System.nanoTime() - start;
                    allocation[i] = memory == null ? -1 : memory.getCurrentThreadAllocatedBytes() - bytes;
                }
            }
            Arrays.sort(elapsed); Arrays.sort(allocation);
            System.out.printf("Planner benchmark: mode=%s seed=42 stops=100 trips=%d queries=%d noRoute=%d p50ms=%.3f p95ms=%.3f allocatedP95=%d java=%s%n",
                dual ? "dual" : "single", trips.size(), elapsed.length, missed, elapsed[49] / 1e6,
                elapsed[94] / 1e6, allocation[94], System.getProperty("java.version"));
        }
    }
}
