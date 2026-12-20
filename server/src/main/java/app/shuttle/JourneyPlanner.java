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
    private record Node(String stop, long time) {}

    private final TransitService transit;
    private final JdbcTemplate db;

    JourneyPlanner(TransitService transit, JdbcTemplate db) {
        this.transit = transit;
        this.db = db;
    }

    Journey plan(String origin, String destination, long departure) {
        var stops = transit.stops().stream().map(TransitService.Stop::id).toList();
        if (!stops.contains(origin) || !stops.contains(destination) || departure < 0) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        long horizon = Math.addExact(departure, 172800);
        var trips = transit.trips(departure, horizon);
        var paths = db.query("SELECT origin_id, destination_id, seconds FROM footpaths",
            (r, n) -> new Footpath(r.getString(1), r.getString(2), r.getInt(3)));
        return solve(origin, destination, departure, trips, paths);
    }

    static Journey solve(String origin, String destination, long departure,
                         List<TransitService.Trip> trips, List<Footpath> paths) {
        Map<String, List<TransitService.Trip>> outgoing = new HashMap<>();
        Map<String, List<Footpath>> walking = new HashMap<>();
        for (var trip : trips) outgoing.computeIfAbsent(trip.originId(), key -> new ArrayList<>()).add(trip);
        for (var path : paths) walking.computeIfAbsent(path.origin(), key -> new ArrayList<>()).add(path);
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
