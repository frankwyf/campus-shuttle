package app.shuttle;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class OperationsInsights {
    record CapacitySignal(String tripId, int reserved, int capacity, double utilization, String suggestion) {}
    private final JdbcTemplate db;
    OperationsInsights(JdbcTemplate db) { this.db = db; }

    // Advisory only. Aggregate counts are the only booking data returned.
    List<CapacitySignal> capacity() {
        long now = TransitService.now();
        return db.query("SELECT t.id,t.capacity,COUNT(c.booking_id) FROM trips t LEFT JOIN seat_claims c ON c.trip_id=t.id WHERE t.departure>=? AND t.departure<=? GROUP BY t.id,t.capacity ORDER BY t.departure",
            (r,n) -> {
                int capacity = r.getInt(2), reserved = r.getInt(3);
                double ratio = (double) reserved / capacity;
                return new CapacitySignal(r.getString(1), reserved, capacity, ratio,
                    ratio >= .8 ? "Review reserve capacity" : "Monitor demand");
            }, now, now + 86400);
    }
}
