package app.shuttle;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:assist-evidence;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class AssistantEvidenceTest {
    record Case(String language, String scenario, String question) {}
    @Autowired JdbcTemplate db;
    @Autowired TransitService transit;
    @Autowired AssistantService assistant;
    @Autowired StopNames names;
    @Autowired tools.jackson.databind.ObjectMapper json;

    private String stop() {
        String id=TransitService.id();
        db.update("INSERT INTO stops(id,name) VALUES (?,?)",id,"Synthetic " + id);
        return id;
    }
    private String trip(String a, String b, long departure, long duration) {
        String id=TransitService.id();
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES (?,?,?,?,?,2,'Synthetic')",
            id,a,b,departure,departure+duration);
        return id;
    }

    @Test
    void frozenEvidenceAcrossLanguagesAndMidnight() throws Exception {
        String a=stop(), b=stop(), c=stop(), isolated=stop();
        long midnight=(TransitService.now()/86400+1)*86400;
        String original=trip(a,c,midnight+60,300);
        String first=trip(a,b,midnight+900,300), second=trip(b,c,midnight+1500,300);
        String direct=trip(a,c,midnight+1200,1800);
        var booking=transit.book("passenger",original,1,TransitService.id());
        transit.cancelTrip(original,"Synthetic","dispatcher");
        for (String language : java.util.List.of("en","zh-CN","ja")) {
            String alias=switch(language) { case "en" -> "Shared Station"; case "ja" -> "同名駅"; default -> "同名站"; };
            names.add(a,language,alias,"dispatcher");
            names.add(b,language,alias,"dispatcher");
        }
        int countBefore=db.queryForObject("SELECT COUNT(*) FROM bookings",Integer.class);
        var counts=new java.util.TreeMap<String,java.util.Map<String,Long>>();
        try (var input=getClass().getResourceAsStream("/assistant-evidence-holdout.json")) {
            for (var cse : json.readValue(input,Case[].class)) {
                var q=switch(cse.scenario()) {
                    case "journey" -> new AssistantService.Question(cse.question(),false,cse.language(),a,c,midnight,"UTC");
                    case "none" -> new AssistantService.Question(cse.question(),false,cse.language(),a,isolated,midnight,"UTC");
                    case "rebook" -> new AssistantService.Question(cse.question(),false,cse.language(),null,null,null,null,booking.id());
                    default -> new AssistantService.Question(cse.question(),false,cse.language());
                };
                long start=System.nanoTime();
                var answer=assistant.answer(q,"passenger");
                long elapsed=System.nanoTime()-start;
                var group=counts.computeIfAbsent(cse.language(),k -> new java.util.TreeMap<>());
                group.merge("cases",1L,Long::sum);
                group.merge("elapsedMicros",elapsed/1000,Long::sum);
                group.merge("intentChecks",1L,Long::sum);
                if (!answer.provider().equals("model")) group.merge("localResponses",1L,Long::sum);
                switch(cse.scenario()) {
                    case "journey", "rebook" -> {
                        assertThat(answer.resolution().intent()).isEqualTo(cse.scenario().equals("rebook") ? "rebook" : "journey");
                        group.merge("timeChecks",1L,Long::sum);
                        group.merge("factChecks",1L,Long::sum);
                        group.merge("referenceChecks",1L,Long::sum);
                        assertThat(answer.recommendations()).hasSize(2);
                        assertThat(answer.recommendations().getFirst().objective()).isEqualTo("EARLIEST_ARRIVAL");
                        assertThat(answer.recommendations().getFirst().legs()).extracting(AssistantService.Evidence::tripId)
                            .containsExactly(first,second);
                        assertThat(answer.recommendations().getLast().legs()).extracting(AssistantService.Evidence::tripId)
                            .containsExactly(direct);
                        for (var option : answer.recommendations()) for (var leg : option.legs()) {
                            var trip=transit.referencedTrips(java.util.List.of(leg.tripId())).getFirst();
                            assertThat(leg.departure()).isEqualTo(trip.departure());
                            assertThat(leg.arrival()).isEqualTo(trip.arrival());
                            assertThat(leg.availableSeats()).isEqualTo(transit.availability(trip.id()).availableSeats());
                        }
                    }
                    case "clarify" -> {
                        group.merge("clarificationChecks",1L,Long::sum);
                        assertThat(answer.provider()).isEqualTo("clarify");
                    }
                    case "none" -> { assertThat(answer.journey()).isNull(); assertThat(answer.recommendations()).isEmpty(); }
                }
                group.merge("passed",1L,Long::sum);
            }
        }
        assertThat(counts).hasSize(3);
        counts.values().forEach(group -> { assertThat(group.get("cases")).isEqualTo(4); assertThat(group.get("passed")).isEqualTo(4); });
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings",Integer.class)).isEqualTo(countBefore);
        System.out.println("Synthetic assistant evidence holdout " + counts);
    }

    @Test
    void recentDelayIsVisibleAndExpiredObservationFallsBack() {
        String a = stop(), b = stop(), c = stop();
        long now = TransitService.now();
        String first = trip(a, b, now + 600, 300);
        String second = trip(b, c, now + 1050, 300);
        db.update("INSERT INTO telemetry(trip_id,observed_at,delay_seconds,progress) VALUES (?,?,?,?)",
            first, now, 90, 0.5);
        var recent = transit.evidenceStatus(java.util.List.of(first, second), now);
        assertThat(recent.get(first).freshness()).isEqualTo("RECENT");
        assertThat(recent.get(first).delay()).isEqualTo(90);
        assertThat(recent.get(second).freshness()).isEqualTo("UNKNOWN");
        var stale = transit.evidenceStatus(java.util.List.of(first), now + 121).get(first);
        assertThat(stale.freshness()).isEqualTo("STALE");
        assertThat(stale.delay()).isZero();
    }
}
