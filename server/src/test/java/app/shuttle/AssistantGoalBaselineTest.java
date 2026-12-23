package app.shuttle;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.ArrayList;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.assertThat;

class AssistantGoalBaselineTest {
    record Fixture(String clock, List<Case> cases) {}
    record Case(String id, String language, int family, String split, String question,
                String zone, String expected, Long epoch) {}

    @Test
    void measureFrozenGoals() throws Exception {
        var json = new ObjectMapper();
        Fixture fixture;
        try (var input = getClass().getResourceAsStream("/assistant-goals-v1.json")) {
            fixture = json.readValue(input, Fixture.class);
        }
        assertThat(fixture.cases()).hasSize(72);
        var parser = new AssistantIntent(Clock.fixed(Instant.parse(fixture.clock()), ZoneOffset.UTC));
        Map<String, Integer> counts = new TreeMap<>();
        var results = new ArrayList<Map<String, Object>>();
        var elapsed = new ArrayList<Long>();
        for (var c : fixture.cases()) {
            String query = c.question().toLowerCase(java.util.Locale.ROOT);
            String origin = switch (c.language()) { case "ja" -> "北門"; case "zh-CN" -> "北门"; default -> "north gate"; };
            String destination = switch (c.language()) { case "ja" -> "図書館"; case "zh-CN" -> "图书馆"; default -> "library"; };
            String shared = switch (c.language()) { case "ja" -> "同名駅"; case "zh-CN" -> "同名站"; default -> "shared stop"; };
            String from = query.contains(origin) ? origin : shared;
            var matches = List.of(new StopNames.Match(query.indexOf(from), from,
                from.equals(shared) ? List.of("a", "b") : List.of("a")),
                new StopNames.Match(query.indexOf(destination), destination, List.of("c")));
            long start = System.nanoTime();
            var result = parser.resolve(new AssistantService.Question(c.question(), false, c.language(), null, null, null, c.zone()), query, c.language(), matches);
            elapsed.add(System.nanoTime() - start);
            boolean correct = c.expected().equals("clarify") ? result.intent().equals("clarify") :
                result.intent().equals("journey") && c.epoch().equals(
                    c.expected().equals("arrive") ? result.arriveBy() : result.departure());
            String key = c.language() + "/" + c.split();
            counts.merge(key + "/total", 1, Integer::sum);
            assertThat(correct).as(c.id() + " " + c.question()).isTrue();
            if (c.expected().equals("arrive")) assertThat(result.arriveBy()).isEqualTo(c.epoch());
            if (c.expected().equals("fewest")) assertThat(result.objective()).isEqualTo("FEWEST_TRANSFERS");
            if (correct) counts.merge(key + "/correct", 1, Integer::sum);
            results.add(Map.of("id", c.id(), "intent", result.intent(), "correct", correct,
                "kind", result.intent().equals("clarify") ? "clarify" : result.arriveBy() != null ? "arrive" :
                    "FEWEST_TRANSFERS".equals(result.objective()) ? "fewest" : "depart",
                "departure", result.departure() == null ? "unset" : result.departure().toString()));
        }
        System.out.println("Frozen goal baseline " + counts);
        String output = System.getProperty("shuttle.goal.report");
        elapsed.sort(Long::compareTo);
        if (output != null) Files.writeString(Path.of(output), json.writeValueAsString(
            Map.of("clock", fixture.clock(), "counts", counts, "cases", results,
                "parserP95Micros", elapsed.get((int)Math.ceil(elapsed.size() * .95) - 1) / 1000)) + "\n");
    }
}
