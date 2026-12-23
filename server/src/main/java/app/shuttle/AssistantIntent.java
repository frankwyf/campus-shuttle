package app.shuttle;

import java.time.*;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
class AssistantIntent {
    record Resolution(String intent, String origin, String destination, Long departure, String zone,
                      Long arriveBy, String objective, String clarification, List<String> candidates) {
        @com.fasterxml.jackson.annotation.JsonProperty("departureLocal")
        public String departureLocal() { return GoalTime.display(departure, zone); }
        @com.fasterxml.jackson.annotation.JsonProperty("arriveByLocal")
        public String arriveByLocal() { return GoalTime.display(arriveBy, zone); }
        Resolution(String intent, String origin, String destination, Long departure, String zone) {
            this(intent, origin, destination, departure, zone, null, null, null, List.of());
        }
        Resolution(String intent, String origin, String destination, Long departure, String zone,
                   Long arriveBy, String objective, String clarification) {
            this(intent, origin, destination, departure, zone, arriveBy, objective, clarification, List.of());
        }
    }
    private static final Pattern CLOCK = Pattern.compile("(?<![0-9])[0-2]?[0-9]:[0-5][0-9](?![0-9])");
    private static final Pattern OFFSET = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}(?::[0-9]{2})?(?:Z|[+-][0-9]{2}:[0-9]{2})", Pattern.CASE_INSENSITIVE);
    private final Clock clock;
    @org.springframework.beans.factory.annotation.Autowired
    AssistantIntent(StopNames names) { this(Clock.systemUTC()); }
    AssistantIntent(Clock clock) { this.clock = clock; }

    Resolution resolve(AssistantService.Question input, String query, String lang, List<StopNames.Match> matches) {
        if (input.originId() == null && input.destinationId() == null &&
            (matches.stream().anyMatch(m -> m.ids().size() != 1) || matches.size() > 2))
            return new Resolution("clarify", null, null, null, input.zone(), null, null, "stop",
                matches.stream().filter(m -> m.ids().size() > 1).flatMap(m -> m.ids().stream())
                    .distinct().limit(8).toList());
        var goalTime = new GoalTime(clock).resolve(input, query);
        if (goalTime.clarification() != null)
            return new Resolution("clarify", null, null, null, input.zone(), null, null, goalTime.clarification());
        Long time = goalTime.departure() != null ? goalTime.departure() : input.departure();
        String zone = input.zone();
        try {
            if (zone != null) ZoneId.of(zone);
            var offset = OFFSET.matcher(input.question());
            if (offset.find()) {
                var parsed = OffsetDateTime.parse(offset.group().toUpperCase(java.util.Locale.ROOT));
                long epoch = parsed.toEpochSecond();
                if (time != null && time != epoch) throw new DateTimeException("Conflicting time");
                if (zone != null && !ZoneId.of(zone).getRules().getOffset(parsed.toInstant()).equals(parsed.getOffset()))
                    throw new DateTimeException("Conflicting zone offset");
                time = epoch;
                if (zone == null) zone = parsed.getOffset().getId();
            } else if (time == null && CLOCK.matcher(query).find()) throw new DateTimeException("Incomplete time");
            if (time != null && (time < 0 || time > 4102444800L || zone == null)) throw new DateTimeException("Incomplete zone");
        } catch (DateTimeException invalid) {
            return new Resolution("clarify", null, null, null, null);
        }
        if (time == null) { time = clock.instant().getEpochSecond(); zone = "UTC"; }
        String origin = input.originId(), destination = input.destinationId();
        if (origin != null || destination != null) {
            if (origin == null || destination == null || origin.equals(destination))
                return new Resolution("clarify", null, null, time, zone);
            return new Resolution("journey", origin, destination, time, zone, goalTime.arriveBy(), goalTime.objective(), null);
        }
        if (matches.size() == 2) {
            var a = matches.getFirst(); var b = matches.getLast();
            String between = query.substring(a.position()+a.text().length(), b.position()).strip();
            String prefix = query.substring(0, a.position()).strip();
            String suffix = query.substring(b.position()+b.text().length()).strip();
            boolean reverse = (between.equals("from") && prefix.endsWith("to")) ||
                (between.equals("から") && suffix.startsWith("発")) ||
                (between.equals("行き") && suffix.startsWith("発"));
            boolean forward = between.matches("to|到|至|往|から|→|->") ||
                (between.equals("発") && suffix.startsWith("行き"));
            if (!forward && !reverse) return new Resolution("clarify", null, null, time, zone);
            return new Resolution("journey", (reverse ? b : a).ids().getFirst(),
                (reverse ? a : b).ids().getFirst(), time, zone, goalTime.arriveBy(), goalTime.objective(), null);
        }
        if (matches.size() == 1) {
            var m = matches.getFirst();
            String prefix = query.substring(0, m.position()).strip();
            String suffix = query.substring(m.position()+m.text().length()).strip();
            boolean arrival = prefix.endsWith("to") || prefix.endsWith("到") || prefix.endsWith("至") ||
                suffix.startsWith("着") || suffix.startsWith("到达");
            boolean departure = prefix.endsWith("from") || prefix.endsWith("从") ||
                suffix.startsWith("発") || suffix.startsWith("から") || suffix.startsWith("の次の便") ||
                suffix.startsWith("下一班") || prefix.endsWith("next") || suffix.startsWith("次の便");
            if (arrival) return new Resolution("arrivals", null, m.ids().getFirst(), time, zone);
            if (departure) return new Resolution("departures", m.ids().getFirst(), null, time, zone);
            return new Resolution("clarify", null, null, time, zone);
        }
        return new Resolution("general", null, null, time, zone);
    }
}
