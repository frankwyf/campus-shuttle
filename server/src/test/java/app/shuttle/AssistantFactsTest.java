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
