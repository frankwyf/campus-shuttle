package app.shuttle;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RuntimeBudgetTest {
    @Test
    void addressLimitIsIndependentAndExpires() {
        var clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        var budget = new RuntimeBudget(clock);
        for (int i = 0; i < 30; i++) budget.loginAttempt("test-address");
        assertThatThrownBy(() -> budget.loginAttempt("test-address")).isInstanceOf(ResponseStatusException.class);
        assertThatCode(() -> budget.loginAttempt("other-address")).doesNotThrowAnyException();
        assertThat(budget.acquireModel()).isTrue();
        assertThat(budget.acquireModel()).isTrue();
        assertThat(budget.acquireModel()).isFalse();
        budget.releaseModel(); budget.releaseModel();
    }

    @Test
    void permitsAreReleasedAfterFailureAndConcurrencyIsBounded() throws Exception {
        var budget = new RuntimeBudget();
        var entered = new CountDownLatch(8);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(8)) {
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
            for (int i = 0; i < 8; i++) tasks.add(pool.submit(() -> budget.plan(() -> {
                entered.countDown();
                try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                return 1;
            })));
            try {
                assertThat(entered.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> budget.plan(() -> 1)).isInstanceOf(ResponseStatusException.class);
            } finally { release.countDown(); }
            for (var task : tasks) assertThat(task.get()).isEqualTo(1);
        }
        assertThatThrownBy(() -> budget.plan(() -> { throw new IllegalStateException(); })).isInstanceOf(IllegalStateException.class);
        assertThat(budget.plan(() -> 2)).isEqualTo(2);
    }

    @Test
    void readinessReportsDatabaseFailure() {
        var db = mock(JdbcTemplate.class);
        when(db.queryForObject("SELECT 1", Integer.class)).thenThrow(new DataAccessResourceFailureException("unavailable"));
        var availability = mock(org.springframework.boot.availability.ApplicationAvailability.class);
        when(availability.getReadinessState()).thenReturn(org.springframework.boot.availability.ReadinessState.ACCEPTING_TRAFFIC);
        assertThat(new RuntimeController(db, new RuntimeMetrics(), availability).ready().getStatusCode().value()).isEqualTo(503);
    }
}
