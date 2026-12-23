package app.shuttle;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class GoalTimeTest {
    private GoalTime at(String instant) {
        return new GoalTime(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    private AssistantService.Question question(String text, String zone, Long departure) {
        return new AssistantService.Question(text, false, "en", "a", "b", departure, zone);
    }

    @Test
    void daylightSavingGapsAndOverlapsRequireAnOffset() {
        var spring = at("2030-03-09T12:00:00Z");
        var fall = at("2030-11-02T12:00:00Z");
        assertThat(spring.resolve(question("tomorrow 02:30", "America/New_York", null),
            "tomorrow 02:30").clarification()).isEqualTo("offset");
        assertThat(fall.resolve(question("tomorrow 01:30", "America/New_York", null),
            "tomorrow 01:30").clarification()).isEqualTo("offset");
    }

    @Test
    void unsupportedDatesRequireConfirmationAndExplicitDepartureCanResolveThem() {
        var time = at("2030-04-10T07:30:00Z");
        var q = question("next Monday 09:00", "UTC", null);
        assertThat(time.resolve(q, q.question()).clarification()).isEqualTo("time");
        var confirmed = question(q.question(), "UTC", 1902128400L);
        assertThat(time.resolve(confirmed, confirmed.question()).departure()).isEqualTo(1902128400L);
    }

    @Test
    void tomorrowDeadlineStartsAtTheNextLocalDay() {
        var time = at("2030-04-10T07:30:00Z");
        var q = question("tomorrow arrive by 08:40", "Asia/Tokyo", null);
        var result = time.resolve(q, q.question());
        assertThat(result.departure()).isEqualTo(Instant.parse("2030-04-10T15:00:00Z").getEpochSecond());
        assertThat(result.arriveBy()).isEqualTo(Instant.parse("2030-04-10T23:40:00Z").getEpochSecond());
    }

    @Test
    void structuredDeadlineResolvesAnUnspecifiedTimeWindow() {
        var time = at("2030-04-10T07:30:00Z");
        long deadline = Instant.parse("2030-04-10T09:00:00Z").getEpochSecond();
        var q = new AssistantService.Question("arrive by this morning", false, "en",
            "a", "b", null, "UTC", null, deadline);
        assertThat(time.resolve(q, q.question()).arriveBy()).isEqualTo(deadline);
        var invalid = new AssistantService.Question(q.question(), false, "en",
            "a", "b", null, "UTC", null, deadline - 7200);
        assertThat(time.resolve(invalid, invalid.question()).clarification()).isEqualTo("time");
    }

    @Test
    void displayUsesTheRequestedZoneAndItsOffset() {
        long instant = Instant.parse("2030-04-10T07:30:00Z").getEpochSecond();
        assertThat(GoalTime.display(instant, "Asia/Tokyo")).isEqualTo("2030-04-10 16:30 +09:00");
        assertThat(GoalTime.display(instant, "America/New_York")).isEqualTo("2030-04-10 03:30 -04:00");
        assertThat(GoalTime.display(instant, "invalid")).isNull();
    }
}
