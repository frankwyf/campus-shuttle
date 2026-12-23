package app.shuttle;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:resumable;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class ResumableRebookingTest {
    @Autowired TransitService transit;
    @Autowired RebookingService drafts;
    @Autowired JdbcTemplate db;

    private String stop() {
        String id = TransitService.id();
        db.update("INSERT INTO stops(id,name) VALUES (?,?)",id,"Synthetic " + id);
        return id;
    }
    private String trip(String from, String to, long departure, int capacity) {
        String id = TransitService.id();
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES (?,?,?,?,?,?,?)",
            id,from,to,departure,departure+600,capacity,"Synthetic");
        return id;
    }

    @Test
    void lostResponseAndFullSecondLegCanBeRecoveredAndClosed() {
        String a=stop(), b=stop(), c=stop();
        long now=TransitService.now()+3600;
        String original=trip(a,c,now,2), first=trip(a,b,now+900,2), second=trip(b,c,now+1800,1);
        String later=trip(b,c,now+2700,2);
        var booking=transit.book("passenger",original,1,TransitService.id());
        String ticket=transit.ticket("passenger",booking.id()).code();
        transit.cancelTrip(original,"Synthetic disruption","dispatcher");
        var draft=drafts.create("passenger",booking.id(),java.util.List.of(first,second));
        assertThat(drafts.create("passenger",booking.id(),java.util.List.of(first,second)).id()).isEqualTo(draft.id());
        assertThatThrownBy(() -> drafts.confirm("observer",draft.id(),0,first,1)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> drafts.confirm("passenger",draft.id(),1,second,1)).isInstanceOf(ResponseStatusException.class);
        var confirmed=drafts.confirm("passenger",draft.id(),0,first,1);
        assertThat(drafts.confirm("passenger",draft.id(),0,first,1)).isEqualTo(confirmed);
        assertThat(drafts.list("passenger")).contains(confirmed);
        assertThat(drafts.list("observer")).isEmpty();
        assertThatThrownBy(() -> transit.board("inspector",original,ticket)).isInstanceOf(ResponseStatusException.class);
        // Another synthetic passenger wins the last seat after the plan was selected.
        String other=TransitService.id();
        db.update("INSERT INTO accounts(id,username,password_hash,account_role,enabled) " +
            "SELECT ?,?,password_hash,'PASSENGER',TRUE FROM accounts WHERE id='passenger'",other,other);
        transit.book(other,second,1,TransitService.id());
        assertThatThrownBy(() -> drafts.confirm("passenger",draft.id(),1,second,1)).isInstanceOf(ResponseStatusException.class);
        assertThat(drafts.list("passenger").getFirst().legs().get(0).bookingState()).isEqualTo("CONFIRMED");
        assertThat(drafts.list("passenger").getFirst().legs().get(1).bookingId()).isNull();
        var remaining=drafts.remaining("passenger",draft.id());
        assertThat(remaining.origin()).isEqualTo(b);
        assertThat(remaining.options()).anyMatch(o -> o.journey().legs().stream().anyMatch(l -> later.equals(l.tripId())));
        assertThatThrownBy(() -> drafts.remaining("observer",draft.id())).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> drafts.replan("passenger",draft.id(),java.util.List.of(second))).isInstanceOf(ResponseStatusException.class);
        var replanned=drafts.replan("passenger",draft.id(),java.util.List.of(later));
        assertThat(replanned.legs().getFirst().bookingId()).isEqualTo(confirmed.legs().getFirst().bookingId());
        assertThat(replanned.legs().get(1).tripId()).isEqualTo(later);
        assertThatThrownBy(() -> drafts.confirm("passenger",draft.id(),1,second,1)).isInstanceOf(ResponseStatusException.class);
        var completed=drafts.confirm("passenger",draft.id(),1,later,1);
        assertThat(completed.legs().get(1).bookingState()).isEqualTo("CONFIRMED");
        transit.cancel("passenger",completed.legs().get(1).bookingId());
        assertThat(drafts.close("passenger",draft.id()).closed()).isTrue();
        assertThat(drafts.list("passenger")).isEmpty();
        assertThatThrownBy(() -> drafts.confirm("passenger",draft.id(),1,second,1)).isInstanceOf(ResponseStatusException.class);
        transit.cancel("passenger",confirmed.legs().getFirst().bookingId());
    }
    @Test
    void cursorPagesMatchLegacyListingAcrossTiesAndCancellations() {
        String a=stop(), b=stop();
        long from=TransitService.now()+100000;
        for (int i=0;i<7;i++) trip(a,b,from+600,2);
        String cancelled=trip(a,b,from+700,2);
        transit.cancelTrip(cancelled,"Synthetic cancellation","dispatcher");
        var expected=transit.trips(from,from+172800);
        var actual=new java.util.ArrayList<TransitService.Trip>();
        TransitService.TripCursor cursor=null;
        do {
            var page=transit.tripPage(from,cursor == null ? null : cursor.departure(),
                cursor == null ? null : cursor.id(),2);
            actual.addAll(page.items());
            cursor=page.next();
        } while (cursor != null && actual.size() <= expected.size());
        assertThat(actual).containsExactlyElementsOf(expected);
        assertThat(actual).extracting(TransitService.Trip::id).doesNotContain(cancelled).doesNotHaveDuplicates();
    }

}
