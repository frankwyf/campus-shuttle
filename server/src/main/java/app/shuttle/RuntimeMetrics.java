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
    private final Map<String, Counter> counters = new LinkedHashMap<>();
    private final LongAdder modelFallbacks = new LongAdder();
    void modelFallback() { modelFallbacks.increment(); }
    RuntimeMetrics() {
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
        return result;
    }
}

@RestController
class RuntimeController {
    private final JdbcTemplate db;
    private final RuntimeMetrics metrics;
    RuntimeController(JdbcTemplate db, RuntimeMetrics metrics) { this.db = db; this.metrics = metrics; }

    @GetMapping("/api/ready")
    ResponseEntity<Map<String, String>> ready() {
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
