package app.shuttle;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:preview;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class DisruptionPreviewTest {
    @Autowired JdbcTemplate db;
    @Autowired TransitService transit;
    @Autowired OperationsInsights insights;

    @Test
    void previewAllocatesEachSeatPoolOnceWithoutWriting() {
        String a = TransitService.id(), b = TransitService.id();
        db.update("INSERT INTO stops(id,name) VALUES (?,?),(?,?)", a, "Preview A", b, "Preview B");
        long now = TransitService.now(), start = now - 1, end = now + 86400;
        String original = trip(a,b,now+600), candidate = trip(a,b,now+1200), extra = trip(a,b,now+1800);
        transit.book("passenger",original,1,TransitService.id());
        transit.book("passenger",original,2,TransitService.id());
        transit.cancelTrip(original,"Synthetic","dispatcher");
        transit.book("passenger",candidate,1,TransitService.id());
        var request = new OperationsInsights.PreviewRequest(original,start,end,List.of(candidate),extra);
        int before = db.queryForObject("SELECT COUNT(*) FROM bookings",Integer.class);
        var result = insights.preview(request);
        assertThat(result.affected()).isEqualTo(2);
        assertThat(result.current().covered()).isEqualTo(1);
        assertThat(result.withExtra().covered()).isEqualTo(2);
        assertThat(insights.preview(request)).isEqualTo(result);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings",Integer.class)).isEqualTo(before);
        assertThatThrownBy(() -> insights.preview(new OperationsInsights.PreviewRequest(original,start,end,List.of(candidate),candidate)))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    private String trip(String a, String b, long departure) {
        String id = TransitService.id();
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES (?,?,?,?,?,2,'Synthetic')",
            id,a,b,departure,departure+300);
        return id;
    }
}
