package app.shuttle;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class RuntimeMetrics extends OncePerRequestFilter {
    private static class Counter {
        final LongAdder requests = new LongAdder(), nanos = new LongAdder(), limited = new LongAdder();
    }
    enum Operation { PLAN_QUERY, PLAN_SOLVE, PUBLICATION_LOCK, PLAN_CAPACITY, PLAN_CANDIDATES }
    private static final long[] TIME_BOUNDS = {1, 5, 10, 25, 50, 100, 250, 500, 1000, 5000};
    private static final long[] COUNT_BOUNDS = {0, 10, 100, 1000, 5000, 10000, 20000};
    private static class Distribution {
        final long[] bounds;
        final LongAdder[] buckets;
        final LongAdder count = new LongAdder(), total = new LongAdder();
        Distribution(long[] bounds) {
            this.bounds = bounds;
            buckets = new LongAdder[bounds.length + 1];
            java.util.Arrays.setAll(buckets, i -> new LongAdder());
        }
        void add(long value) {
            int i = 0;
            while (i < bounds.length && value > bounds[i]) i++;
            buckets[i].increment(); count.increment(); total.add(value);
        }
        Object snapshot() {
            long n = count.sum();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("count", n); result.put("total", total.sum());
            for (double q : new double[]{.50, .95, .99}) {
                long target = (long)Math.ceil(n*q), seen = 0;
                Object upper = null;
                for (int i = 0; i < bounds.length && n > 0; i++) {
                    seen += buckets[i].sum();
                    if (seen >= target) { upper = bounds[i]; break; }
                }
                result.put("p" + Math.round(q*100) + "UpperBound", upper);
            }
            return result;
        }
    }
    private final Map<Operation, Distribution> operations = new java.util.EnumMap<>(Operation.class);
    private final Map<Operation, LongAdder> cpuNanos = new java.util.EnumMap<>(Operation.class);
    private final java.lang.management.ThreadMXBean threads = java.lang.management.ManagementFactory.getThreadMXBean();
    void observe(Operation operation, long value) { operations.get(operation).add(Math.max(0, value)); }
    <T> T measure(Operation operation, java.util.function.Supplier<T> action) {
        long start = System.nanoTime();
        long cpu = threads.isCurrentThreadCpuTimeSupported() ? threads.getCurrentThreadCpuTime() : -1;
        try { return action.get(); }
        finally {
            long elapsed = System.nanoTime() - start;
            observe(operation, (elapsed + 999999) / 1000000);
            if (cpu >= 0) {
                long end = threads.getCurrentThreadCpuTime();
                if (end >= cpu) cpuNanos.get(operation).add(end-cpu);
            }
        }
    }
    private final Map<String, Counter> counters = new LinkedHashMap<>();
    private final LongAdder modelFallbacks = new LongAdder();
    void modelFallback() { modelFallbacks.increment(); }
    RuntimeMetrics() {
        for (var op : Operation.values()) {
            operations.put(op, new Distribution(op == Operation.PLAN_CANDIDATES || op == Operation.PLAN_CAPACITY ? COUNT_BOUNDS : TIME_BOUNDS));
            cpuNanos.put(op, new LongAdder());
        }
        for (String key : new String[]{"login", "journeys", "assistant", "other"}) counters.put(key, new Counter());
    }
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        String category = path.equals("/api/login") ? "login" : path.startsWith("/api/journeys") ? "journeys"
            : path.equals("/api/assistant") ? "assistant" : "other";
        Counter counter = counters.get(category);
        long start = System.nanoTime();
        try { chain.doFilter(request, response); }
        finally {
            counter.requests.increment();
            counter.nanos.add(System.nanoTime() - start);
            if (response.getStatus() == 429) counter.limited.increment();
        }
    }
    Map<String, Object> snapshot() {
        Map<String, Object> result = new LinkedHashMap<>();
        counters.forEach((key, c) -> result.put(key, Map.of("requests", c.requests.sum(),
            "durationNanos", c.nanos.sum(), "limited", c.limited.sum())));
        result.put("modelFallbacks", modelFallbacks.sum());
        Map<String, Object> details = new LinkedHashMap<>();
        operations.forEach((op, distribution) -> {
            @SuppressWarnings("unchecked") var values = (Map<String, Object>)distribution.snapshot();
            values.put("cpuNanos", cpuNanos.get(op).sum());
            values.put("unit", op == Operation.PLAN_CANDIDATES ? "records" : op == Operation.PLAN_CAPACITY ? "rejections" : "milliseconds");
            details.put(op.name(), values);
        });
        result.put("operations", details);
        return result;
    }
}

@RestController
class RuntimeController {
    private final JdbcTemplate db;
    private final RuntimeMetrics metrics;
    private final org.springframework.boot.availability.ApplicationAvailability availability;
    RuntimeController(JdbcTemplate db, RuntimeMetrics metrics,
                      org.springframework.boot.availability.ApplicationAvailability availability) {
        this.db = db; this.metrics = metrics; this.availability = availability;
    }

    @GetMapping("/api/ready")
    ResponseEntity<Map<String, String>> ready() {
        if (availability.getReadinessState() != org.springframework.boot.availability.ReadinessState.ACCEPTING_TRAFFIC)
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "starting"));
        try {
            db.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(Map.of("status", "ready"));
        } catch (DataAccessException unavailable) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "unavailable"));
        }
    }
    @GetMapping("/api/metrics") @PreAuthorize("hasRole('DISPATCHER')")
    Map<String, Object> metrics() { return metrics.snapshot(); }
}
