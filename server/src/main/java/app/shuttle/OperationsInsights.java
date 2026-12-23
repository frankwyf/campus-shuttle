package app.shuttle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
class OperationsInsights {
    record CapacitySignal(String tripId, int reserved, int capacity, double utilization, String suggestion) {}
    record PreviewRequest(String cancelledTripId, long serviceStart, long serviceEnd,
                          List<String> candidateTripIds, String extraTripId) {}
    record Candidate(String tripId, String origin, String destination, long departure, int freeSeats, boolean cancelled) {}
    record Allocation(String tripId, int seats) {}
    record Scenario(int covered, int remaining, List<Allocation> allocations) {}
    record Preview(String cancelledTripId, long serviceStart, long serviceEnd, int affected,
                   Scenario current, Scenario withExtra) {}

    private final JdbcTemplate db;
    OperationsInsights(JdbcTemplate db) { this.db = db; }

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

    private Candidate candidate(java.sql.ResultSet row, int index) throws java.sql.SQLException {
        return new Candidate(row.getString(1), row.getString(2), row.getString(3), row.getLong(4),
            Math.max(0, row.getInt(5) - row.getInt(6)), row.getBoolean(7));
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    Preview preview(PreviewRequest request) {
        if (request.cancelledTripId() == null || request.cancelledTripId().length() > 36 ||
            request.candidateTripIds() == null || request.candidateTripIds().size() > 16 ||
            request.serviceStart() < 0 || request.serviceEnd() <= request.serviceStart() ||
            request.serviceEnd() - request.serviceStart() > 90000) throw new ResponseStatusException(BAD_REQUEST);
        var ids = new ArrayList<>(request.candidateTripIds());
        if (request.extraTripId() != null && !request.extraTripId().isBlank()) ids.add(request.extraTripId());
        ids.add(request.cancelledTripId());
        if (ids.stream().anyMatch(id -> id == null || id.isBlank() || id.length() > 36) ||
            ids.stream().distinct().count() != ids.size()) throw new ResponseStatusException(BAD_REQUEST);
        String slots = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        var rows = db.query("SELECT t.id,t.origin_id,t.destination_id,t.departure,t.capacity," +
            "(SELECT COUNT(*) FROM seat_claims s WHERE s.trip_id=t.id), " +
            "CASE WHEN c.trip_id IS NULL THEN FALSE ELSE TRUE END FROM trips t " +
            "LEFT JOIN trip_cancellations c ON c.trip_id=t.id WHERE t.id IN (" + slots + ")",
            this::candidate, ids.toArray());
        if (rows.size() != ids.size()) throw new ResponseStatusException(BAD_REQUEST);
        var byId = new HashMap<String, Candidate>();
        rows.forEach(row -> byId.put(row.tripId(), row));
        var original = byId.get(request.cancelledTripId());
        if (!original.cancelled() || original.departure() < request.serviceStart() ||
            original.departure() >= request.serviceEnd()) throw new ResponseStatusException(BAD_REQUEST);
        int affected = db.queryForObject("SELECT COUNT(*) FROM bookings WHERE trip_id=? AND cancellation_source='TRIP' AND booking_state='CANCELLED'",
            Integer.class, original.tripId());
        var base = request.candidateTripIds().stream().map(byId::get).toList();
        var all = new ArrayList<>(base);
        if (request.extraTripId() != null && !request.extraTripId().isBlank()) all.add(byId.get(request.extraTripId()));
        for (var row : all) {
            if (row.cancelled() || !row.origin().equals(original.origin()) ||
                !row.destination().equals(original.destination()) || row.departure() < original.departure() ||
                row.departure() >= request.serviceEnd()) throw new ResponseStatusException(BAD_REQUEST);
        }
        return new Preview(original.tripId(), request.serviceStart(), request.serviceEnd(), affected,
            allocate(affected, base), allocate(affected, all));
    }

    private Scenario allocate(int affected, List<Candidate> candidates) {
        int remaining = affected;
        var allocations = new ArrayList<Allocation>();
        for (var candidate : candidates.stream().sorted(Comparator.comparingLong(Candidate::departure)
                .thenComparing(Candidate::tripId)).toList()) {
            int count = Math.min(remaining, candidate.freeSeats());
            allocations.add(new Allocation(candidate.tripId(), count));
            remaining -= count;
        }
        return new Scenario(affected - remaining, remaining, List.copyOf(allocations));
    }
}
