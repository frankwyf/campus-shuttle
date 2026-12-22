package app.shuttle;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:lifecycle;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
class AccountLifecycleTest {
    @Autowired AccountService accounts;
    @Autowired AuthService auth;
    @Autowired MockMvc mvc;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder passwords;

    private String login(String user, String password) {
        return auth.login(user, password, UUID.randomUUID().toString()).token();
    }

    @Test
    void legacyLoginAndLifecycleRevokeEverySession() throws Exception {
        var account = accounts.create("lifecycle-user", "initial-test-password", "PASSENGER", "dispatcher");
        String first = login(account.username(), "initial-test-password");
        String second = login(account.username(), "initial-test-password");
        String dispatcher = login("dispatcher", "integration-test-password");
        mvc.perform(post("/api/accounts/" + account.id() + "/disable").header("Authorization", "Bearer " + first))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/accounts/" + account.id() + "/disable").header("Authorization", "Bearer " + dispatcher))
            .andExpect(status().isOk());
        for (String token : new String[] {first, second}) {
            mvc.perform(get("/api/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        }
        assertThatThrownBy(() -> login(account.username(), "initial-test-password")).isInstanceOf(ResponseStatusException.class);
        String disabledHash = db.queryForObject("SELECT password_hash FROM accounts WHERE id=?", String.class, account.id());
        assertThat(passwords.matches("initial-test-password", disabledHash)).isFalse();
        assertThatThrownBy(() -> accounts.resetPassword(account.id(), "replacement-test-password", "dispatcher"))
            .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> accounts.disable("dispatcher", "dispatcher")).isInstanceOf(ResponseStatusException.class);
        var other = accounts.create("reset-user", "initial-test-password", "INSPECTOR", "dispatcher");
        String old = login(other.username(), "initial-test-password");
        accounts.resetPassword(other.id(), "replacement-test-password", "dispatcher");
        assertThat(auth.resolve(old)).isEmpty();
        assertThatThrownBy(() -> login(other.username(), "initial-test-password")).isInstanceOf(ResponseStatusException.class);
        assertThat(auth.resolve(login(other.username(), "replacement-test-password"))).isPresent();
    }

    @Test
    void expiredSessionsAreRemovedInBoundedBatches() {
        var rows = new java.util.ArrayList<Object[]>();
        for (int i = 0; i < 250; i++)
            rows.add(new Object[]{AuthService.hash("synthetic-expired-" + i), "passenger", 1L});
        db.batchUpdate("INSERT INTO sessions(token_hash,account_id,expires_at) VALUES (?,?,?)", rows);
        login("passenger", "integration-test-password");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM sessions WHERE expires_at=1", Integer.class)).isEqualTo(150);
        login("passenger", "integration-test-password");
        login("passenger", "integration-test-password");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM sessions WHERE expires_at=1", Integer.class)).isZero();
    }

    @Test
    void concurrentLoginCannotSurviveDisable() throws Exception {
        var account = accounts.create("race-user", "initial-test-password", "PASSENGER", "dispatcher");
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var login = pool.submit(() -> {
                start.await();
                try { return login(account.username(), "initial-test-password"); }
                catch (ResponseStatusException rejected) { return null; }
            });
            var disable = pool.submit(() -> { start.await(); accounts.disable(account.id(), "dispatcher"); return true; });
            start.countDown();
            assertThat(disable.get()).isTrue();
            String token = login.get();
            if (token != null) assertThat(auth.resolve(token)).isEmpty();
        }
    }
}
