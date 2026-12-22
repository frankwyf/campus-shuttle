package app.shuttle;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class RuntimeMetricsTest {
    @Test
    void boundedDistributionsReportUpperBoundsAndPreserveLegacyCounters() {
        var metrics = new RuntimeMetrics();
        metrics.observe(RuntimeMetrics.Operation.PLAN_QUERY, 3);
        metrics.observe(RuntimeMetrics.Operation.PLAN_QUERY, 30);
        metrics.observe(RuntimeMetrics.Operation.PLAN_CANDIDATES, 50000);
        var operations = (java.util.Map<?, ?>)metrics.snapshot().get("operations");
        var query = (java.util.Map<?, ?>)operations.get("PLAN_QUERY");
        var candidates = (java.util.Map<?, ?>)operations.get("PLAN_CANDIDATES");
        assertThat(query.get("p50UpperBound")).isEqualTo(5L);
        assertThat(query.get("p95UpperBound")).isEqualTo(50L);
        assertThat(candidates.get("p99UpperBound")).isNull();
        assertThat(metrics.snapshot()).containsKeys("login", "journeys", "assistant", "other", "modelFallbacks");
    }
}
