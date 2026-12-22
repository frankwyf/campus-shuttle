package app.shuttle;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:assistantfacts;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class AssistantFactsTest {
    @Autowired JdbcTemplate db;
    @Autowired StopNames names;
    @Autowired AssistantService assistant;
    @Autowired tools.jackson.databind.ObjectMapper json;
    @Autowired TransitService transit;
    @Autowired JourneyPlanner planner;
    @Autowired AssistantIntent intents;
    @Autowired RuntimeBudget budget;
    @Autowired RuntimeMetrics metrics;
    record EvaluationCase(String language, String question, String intent, String provider, java.util.List<String> tripIds, String origin, String destination) {}
    record Case(String language, String question, String provider, boolean journey) {}

    @Test
    void frozenThreeLanguageIntentsAndReferences() throws Exception {
        try (var input = getClass().getResourceAsStream("/assistant-regression.json")) {
            for (var c : json.readValue(input, Case[].class)) {
                var result = assistant.answer(new AssistantService.Question(c.question(), false, c.language()), "passenger");
                assertThat(result.provider()).as(c.language() + " intent").isEqualTo(c.provider());
                assertThat(result.journey() != null).as(c.language() + " journey").isEqualTo(c.journey());
                if (result.journey() != null) {
                    var expected = result.journey().legs().stream().map(JourneyPlanner.Leg::tripId)
                        .filter(java.util.Objects::nonNull).toList();
                    assertThat(result.sources()).extracting(TransitService.Trip::id).containsExactlyElementsOf(expected);
                } else if (c.provider().equals("timetable")) {
                    assertThat(result.sources()).as(c.language() + " sources").isNotEmpty();
                }
            }
        }
    }

    @Test
    void frozenEvaluationChecksIntentEntitiesTimeAndExactReferences() throws Exception {
        try (var input = getClass().getResourceAsStream("/assistant-evaluation-v1.json")) {
            var cases = json.readValue(input, EvaluationCase[].class);
            for (String language : java.util.List.of("en", "zh-CN", "ja"))
                assertThat(java.util.Arrays.stream(cases).filter(c -> c.language().equals(language)).count()).isEqualTo(20);
            for (var c : cases) {
                var answer = assistant.answer(new AssistantService.Question(c.question(), false, c.language()), "passenger");
                assertThat(answer.resolution().intent()).as(c.question() + " intent").isEqualTo(c.intent());
                assertThat(answer.provider()).as(c.question() + " fallback").isEqualTo(c.provider());
                assertThat(answer.sources()).as(c.question() + " references").extracting(TransitService.Trip::id)
                    .containsExactlyElementsOf(c.tripIds());
                assertThat(answer.resolution().origin()).as(c.question() + " origin").isEqualTo(c.origin());
                assertThat(answer.resolution().destination()).as(c.question() + " destination").isEqualTo(c.destination());
                if (!c.intent().equals("clarify"))
                    assertThat(answer.resolution().departure()).as(c.question() + " time").isNotNull();
            }
        }
    }

    record TimeCase(String language, String question, String zone, String intent, Long epoch, String expectedZone) {}

    @Test
    void frozenTimeAndZoneHoldout() throws Exception {
        var frozen = new AssistantIntent(java.time.Clock.fixed(java.time.Instant.parse("2030-01-01T00:00:00Z"), java.time.ZoneOffset.UTC));
        try (var input = getClass().getResourceAsStream("/assistant-holdout-v2.json")) {
            var cases = json.readValue(input, TimeCase[].class);
            for (String language : java.util.List.of("en", "zh-CN", "ja"))
                assertThat(java.util.Arrays.stream(cases).filter(c -> c.language().equals(language)).count()).isEqualTo(6);
            for (var c : cases) {
                String query = c.question().toLowerCase(java.util.Locale.ROOT);
                var inputQuestion = new AssistantService.Question(c.question(), false, c.language(), null, null, null, c.zone());
                var result = frozen.resolve(inputQuestion, query, c.language(), names.match(query, c.language()));
                assertThat(result.intent()).as(c.question()).isEqualTo(c.intent());
                assertThat(result.departure()).as(c.question()).isEqualTo(c.epoch());
                assertThat(result.zone()).as(c.question()).isEqualTo(c.expectedZone());
                if (c.intent().equals("journey")) {
                    assertThat(result.origin()).isEqualTo("north");
                    assertThat(result.destination()).isEqualTo("south");
                }
            }
        }
    }

    @Test
    void localProviderComparisonKeepsFactsAndFallsBack() throws Exception {
        var client = org.mockito.Mockito.mock(ModelClient.class);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        org.mockito.Mockito.when(client.explain(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
            .thenAnswer(invocation -> {
                java.util.Map<?,?> payload = invocation.getArgument(1);
                String encoded = json.writeValueAsString(payload);
                assertThat(encoded).doesNotContain("synthetic-account-secret", "bookingId", "question");
                var messages = (java.util.List<?>)payload.get("messages");
                String instruction = (String)((java.util.Map<?,?>)messages.getFirst()).get("content");
                String facts = (String)((java.util.Map<?,?>)messages.getLast()).get("content");
                var matcher = java.util.regex.Pattern.compile("Use intent (\\w+),").matcher(instruction);
                assertThat(matcher.find()).isTrue();
                var data = json.readValue(facts, java.util.Map.class);
                var ids = ((java.util.List<?>)data.get("trips")).stream()
                    .map(row -> ((java.util.Map<?,?>)row).get("id")).toList();
                if (calls.incrementAndGet() % 3 == 0) return java.util.Optional.of("invalid output");
                return java.util.Optional.of(json.writeValueAsString(java.util.Map.of(
                    "intent", matcher.group(1), "style", "detailed", "tripIds", ids)));
            });
        var service = new AssistantService(transit, planner, names, intents, client, json, "synthetic", "local-stub", budget, metrics);
        var counts = new java.util.HashMap<String, int[]>();
        try (var input = getClass().getResourceAsStream("/assistant-evaluation-v1.json")) {
            int index = 0;
            for (var c : json.readValue(input, EvaluationCase[].class)) {
                var local = service.answer(new AssistantService.Question(c.question(), false, c.language()), "synthetic-account-secret");
                var selected = service.answer(new AssistantService.Question(c.question(), true, c.language()), "synthetic-account-secret-" + index++);
                assertThat(selected.sources()).as(c.question()).extracting(TransitService.Trip::id)
                    .containsExactlyElementsOf(local.sources().stream().map(TransitService.Trip::id).toList());
                assertThat(selected.resolution().intent()).isEqualTo(local.resolution().intent());
                assertThat(selected.resolution().origin()).isEqualTo(local.resolution().origin());
                assertThat(selected.resolution().destination()).isEqualTo(local.resolution().destination());
                int[] group = counts.computeIfAbsent(c.language(), k -> new int[3]);
                group[0]++;
                if (selected.provider().equals("model")) group[1]++;
                if (!selected.provider().equals("model")) group[2]++;
            }
        }
        assertThat(counts.keySet()).containsExactlyInAnyOrder("en", "zh-CN", "ja");
        for (var group : counts.values()) { assertThat(group[0]).isEqualTo(20); assertThat(group[1]).isPositive(); }
        assertThat(calls.get()).isPositive();
    }

    @Test
    void modelCannotAddOrAlterFacts() {
        var client = org.mockito.Mockito.mock(ModelClient.class);
        var service = new AssistantService(transit, planner, names, intents, client, json, "synthetic", "test-model", budget, metrics);
        org.mockito.Mockito.when(client.explain(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
            .thenReturn(java.util.Optional.of("{\"intent\":\"departures\",\"style\":\"detailed\",\"tripIds\":[\"trip-1\",\"trip-3\"]}"))
            .thenReturn(java.util.Optional.of("{\"intent\":\"departures\",\"style\":\"detailed\",\"tripIds\":[\"invented\"]}"))
            .thenReturn(java.util.Optional.of("free text with invented times"))
            .thenReturn(java.util.Optional.empty());
        var question = new AssistantService.Question("next North Gate", true, "en");
        assertThat(service.answer(question, "passenger").provider()).isEqualTo("model");
        for (int i = 0; i < 3; i++) {
            var answer = service.answer(question, "passenger");
            assertThat(answer.provider()).isEqualTo("timetable");
            assertThat(answer.sources()).extracting(TransitService.Trip::id).containsExactly("trip-1", "trip-3");
        }
    }

    @Test
    void structuredTimeAndMissingZone() {
        var question = new AssistantService.Question("Plan journey", false, "en", "north", "south",
            TransitService.now(), "UTC");
        assertThat(assistant.answer(question, "passenger").resolution().intent()).isEqualTo("journey");
        var missingZone = new AssistantService.Question("Plan journey", false, "en", "north", "south",
            TransitService.now(), null);
        assertThat(assistant.answer(missingZone, "passenger").provider()).isEqualTo("clarify");
    }

    @Test
    void sourcesFollowThePlannedTripBeyondTheFirstDayAndClarifyAliases() {
        db.update("INSERT INTO stops(id,name) VALUES ('assist-a','Test Origin'),('assist-b','Test End')");
        long departure = TransitService.now() + 36 * 3600;
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES ('assist-trip','assist-a','assist-b',?,?,10,'Synthetic')",
            departure, departure + 600);
        names.add("assist-a", "ja", "試験北", "dispatcher");
        names.add("assist-b", "ja", "試験南", "dispatcher");
        var answer = assistant.answer(new AssistantService.Question("試験北から試験南", false, "ja"), "passenger");
        assertThat(answer.journey()).isNotNull();
        assertThat(answer.sources()).extracting(TransitService.Trip::id).containsExactly("assist-trip");
        names.add("assist-a", "zh-CN", "同名站", "dispatcher");
        names.add("assist-b", "zh-CN", "同名站", "dispatcher");
        assertThat(assistant.answer(new AssistantService.Question("同名站下一班", false, "zh-CN"), "passenger").provider())
            .isEqualTo("clarify");
        assertThat(assistant.answer(new AssistantService.Question("キャンセル", false, "ja"), "passenger").provider()).isEqualTo("guide");
    }
}
