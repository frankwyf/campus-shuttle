package app.shuttle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
class JourneyPlanner {
    record Footpath(String origin, String destination, int seconds) {}
    record Leg(String tripId, String origin, String destination, long departure, long arrival) {}
    record Journey(long arrival, List<Leg> legs) {}
    record JourneyOption(String objective, int transfers, Journey journey) {}
    private record Node(String stop, long time) {}
    private static final int MAX_TRIPS = 20000, MAX_PATHS = 10000, MAX_WORK = 2000000;
    private static ResponseStatusException capacityExceeded() {
        return new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
            "Timetable exceeds the planning budget");
    }
    private static class Work {
        private int count;
        void add(int amount) {
            if (amount > MAX_WORK - count) throw capacityExceeded();
            count += amount;
        }
    }
    private record Label(String stop, long time, int boardings, String key, Label previous, Leg leg) {}

    private final TransitService transit;
    private final JdbcTemplate db;
    private final RuntimeBudget budget;
    private final RuntimeMetrics metrics;

    JourneyPlanner(TransitService transit, JdbcTemplate db, RuntimeBudget budget, RuntimeMetrics metrics) {
        this.transit = transit;
        this.db = db;
        this.budget = budget;
        this.metrics = metrics;
    }

    Journey plan(String origin, String destination, long departure) {
        return budget.plan(() -> {
            var network = metrics.measure(RuntimeMetrics.Operation.PLAN_QUERY, () -> network(origin, destination, departure));
            return measuredSolve(() -> solve(origin, destination, departure, network.trips(), network.paths()));
        });
    }

    private <T> T measuredSolve(java.util.function.Supplier<T> solve) {
        try { return metrics.measure(RuntimeMetrics.Operation.PLAN_SOLVE, solve); }
        catch (ResponseStatusException error) {
            if (error.getStatusCode().value() == 503) metrics.observe(RuntimeMetrics.Operation.PLAN_CAPACITY, 1);
            throw error;
        }
    }

    private record Network(List<TransitService.Trip> trips, List<Footpath> paths) {}

    private Network network(String origin, String destination, long departure) {
        return network(origin, destination, departure, false);
    }

    private Network network(String origin, String destination, long departure, boolean seatsOnly) {
        if (origin == null || destination == null || origin.length() > 36 || destination.length() > 36 || departure < 0)
            throw new ResponseStatusException(BAD_REQUEST);
        int found = db.queryForObject("SELECT COUNT(*) FROM stops WHERE id IN (?,?)", Integer.class, origin, destination);
        if (found != (origin.equals(destination) ? 1 : 2)) throw new ResponseStatusException(BAD_REQUEST);
        long horizon = Math.addExact(departure, 172800);
        var trips = db.query("SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id) AND departure>=? AND departure<=?" +
            (seatsOnly ? " AND (SELECT COUNT(*) FROM seat_claims s WHERE s.trip_id=trips.id)<capacity" : "") +
            " ORDER BY departure,id LIMIT 20001",
            (r,n) -> new TransitService.Trip(r.getString(1),r.getString(2),r.getString(3),r.getLong(4),r.getLong(5),r.getInt(6),r.getString(7)),
            departure, horizon);
        metrics.observe(RuntimeMetrics.Operation.PLAN_CANDIDATES, trips.size());
        if (trips.size() > MAX_TRIPS) {
            metrics.observe(RuntimeMetrics.Operation.PLAN_CAPACITY, 1);
            throw capacityExceeded();
        }
        var paths = db.query("SELECT origin_id, destination_id, seconds FROM footpaths LIMIT 10001",
            (r, n) -> new Footpath(r.getString(1), r.getString(2), r.getInt(3)));
        if (paths.size() > MAX_PATHS) {
            metrics.observe(RuntimeMetrics.Operation.PLAN_CAPACITY, 1);
            throw capacityExceeded();
        }
        return new Network(trips, paths);
    }

    List<JourneyOption> options(String origin, String destination, long departure) {
        return budget.plan(() -> {
            var network = metrics.measure(RuntimeMetrics.Operation.PLAN_QUERY, () -> network(origin, destination, departure));
            return measuredSolve(() -> solveOptions(origin, destination, departure, network.trips(), network.paths()));
        });
    }

    List<JourneyOption> availableOptions(String origin, String destination, long departure) {
        try {
            return budget.plan(() -> {
                var network = metrics.measure(RuntimeMetrics.Operation.PLAN_QUERY,
                    () -> network(origin,destination,departure,true));
                return measuredSolve(() -> solveOptions(origin,destination,departure,network.trips(),network.paths()));
            });
        } catch (ResponseStatusException error) {
            if (error.getStatusCode().value() == 404) return List.of();
            throw error;
        }
    }

    List<JourneyOption> alternatives(TransitService.Disruption disruption) {
        try {
            return budget.plan(() -> {
                long now = TransitService.now();
                var network = metrics.measure(RuntimeMetrics.Operation.PLAN_QUERY,
                    () -> network(disruption.originId(), disruption.destinationId(), now, true));
                return measuredSolve(() -> solveOptions(disruption.originId(), disruption.destinationId(),
                    now, network.trips(), network.paths()));
            });
        } catch (ResponseStatusException error) {
            if (error.getStatusCode().value() == 404) return List.of();
            throw error;
        }
    }

    static List<JourneyOption> solveOptions(String origin, String destination, long departure,
                                           List<TransitService.Trip> trips, List<Footpath> paths) {
        Map<String, List<TransitService.Trip>> outgoing = new HashMap<>();
        Map<String, List<Footpath>> walking = new HashMap<>();
        for (var trip : trips) outgoing.computeIfAbsent(trip.originId(), key -> new ArrayList<>()).add(trip);
        for (var path : paths) walking.computeIfAbsent(path.origin(), key -> new ArrayList<>()).add(path);
        var work = new Work();
        var order = Comparator.comparingLong(Label::time).thenComparingInt(Label::boardings).thenComparing(Label::key);
        var queue = new PriorityQueue<Label>(order);
        Map<String, List<Label>> frontier = new HashMap<>();
        var initial = new Label(origin, departure, 0, "", null, null);
        frontier.computeIfAbsent(origin, key -> new ArrayList<>()).add(initial);
        queue.add(initial);
        while (!queue.isEmpty()) {
            var current = queue.remove();
            if (!frontier.get(current.stop()).contains(current) || current.stop().equals(destination)) continue;
            long ready = current.time() + (current.stop().equals(origin) ? 0 : 120);
            work.add(1 + outgoing.getOrDefault(current.stop(), List.of()).size() + walking.getOrDefault(current.stop(), List.of()).size());
            for (var trip : outgoing.getOrDefault(current.stop(), List.of())) {
                if (trip.departure() < ready || trip.arrival() < trip.departure()) continue;
                var leg = new Leg(trip.id(), current.stop(), trip.destinationId(), trip.departure(), trip.arrival());
                var next = new Label(trip.destinationId(), trip.arrival(), current.boardings() + 1,
                    current.key() + "|T:" + trip.id(), current, leg);
                offer(next, frontier, queue);
            }
            for (var path : walking.getOrDefault(current.stop(), List.of())) {
                if (path.seconds() <= 0) continue;
                long arrival = current.time() + path.seconds();
                var leg = new Leg(null, current.stop(), path.destination(), current.time(), arrival);
                var next = new Label(path.destination(), arrival, current.boardings(),
                    current.key() + "|W:" + path.destination() + ":" + path.seconds(), current, leg);
                offer(next, frontier, queue);
            }
        }
        var candidates = frontier.getOrDefault(destination, List.of());
        if (candidates.isEmpty()) throw new ResponseStatusException(
            org.springframework.http.HttpStatus.NOT_FOUND, "No journey within the timetable");
        var earliest = candidates.stream().min(order).orElseThrow();
        var fewest = candidates.stream().min(Comparator
            .comparingInt((Label label) -> Math.max(0, label.boardings() - 1)).thenComparing(order)).orElseThrow();
        return List.of(option("EARLIEST_ARRIVAL", earliest), option("FEWEST_TRANSFERS", fewest));
    }

    private static void offer(Label next, Map<String, List<Label>> frontier, PriorityQueue<Label> queue) {
        var labels = frontier.computeIfAbsent(next.stop(), key -> new ArrayList<>());
        if (labels.stream().anyMatch(existing -> dominates(existing, next))) return;
        labels.removeIf(existing -> dominates(next, existing));
        if (labels.size() >= 256 || queue.size() >= 50000) throw capacityExceeded();
        labels.add(next);
        queue.add(next);
    }

    private static boolean dominates(Label a, Label b) {
        if (a.time() > b.time() || a.boardings() > b.boardings()) return false;
        return a.time() < b.time() || a.boardings() < b.boardings() || a.key().compareTo(b.key()) <= 0;
    }

    private static JourneyOption option(String objective, Label label) {
        List<Leg> legs = new ArrayList<>();
        for (var at = label; at.leg() != null; at = at.previous()) legs.add(at.leg());
        Collections.reverse(legs);
        return new JourneyOption(objective, Math.max(0, label.boardings() - 1),
            new Journey(label.time(), List.copyOf(legs)));
    }

    static Journey solve(String origin, String destination, long departure,
                         List<TransitService.Trip> trips, List<Footpath> paths) {
        Map<String, List<TransitService.Trip>> outgoing = new HashMap<>();
        Map<String, List<Footpath>> walking = new HashMap<>();
        for (var trip : trips) outgoing.computeIfAbsent(trip.originId(), key -> new ArrayList<>()).add(trip);
        for (var path : paths) walking.computeIfAbsent(path.origin(), key -> new ArrayList<>()).add(path);
        var work = new Work();
        Map<String, Long> best = new HashMap<>();
        Map<String, Leg> previous = new HashMap<>();
        var queue = new PriorityQueue<Node>(Comparator.comparingLong(Node::time).thenComparing(Node::stop));
        best.put(origin, departure);
        queue.add(new Node(origin, departure));
        while (!queue.isEmpty()) {
            Node current = queue.remove();
            if (current.time() != best.get(current.stop())) continue;
            if (current.stop().equals(destination)) {
                List<Leg> legs = new ArrayList<>();
                String stop = destination;
                while (!stop.equals(origin)) {
                    Leg leg = previous.get(stop);
                    legs.add(leg);
                    stop = leg.origin();
                }
                Collections.reverse(legs);
                return new Journey(current.time(), List.copyOf(legs));
            }
            // Allow two minutes for transfers after the initial departure.
            long ready = current.time() + (current.stop().equals(origin) ? 0 : 120);
            work.add(1 + outgoing.getOrDefault(current.stop(), List.of()).size() + walking.getOrDefault(current.stop(), List.of()).size());
            for (var trip : outgoing.getOrDefault(current.stop(), List.of())) {
                if (trip.departure() >= ready && trip.arrival() < best.getOrDefault(trip.destinationId(), Long.MAX_VALUE)) {
                    best.put(trip.destinationId(), trip.arrival());
                    previous.put(trip.destinationId(), new Leg(trip.id(), current.stop(), trip.destinationId(), trip.departure(), trip.arrival()));
                    queue.add(new Node(trip.destinationId(), trip.arrival()));
                }
            }
            for (var path : walking.getOrDefault(current.stop(), List.of())) {
                long arrival = current.time() + path.seconds();
                if (arrival < best.getOrDefault(path.destination(), Long.MAX_VALUE)) {
                    best.put(path.destination(), arrival);
                    previous.put(path.destination(), new Leg(null, current.stop(), path.destination(), current.time(), arrival));
                    queue.add(new Node(path.destination(), arrival));
                }
            }
        }
        throw new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "No journey within the timetable");
    }
}
