package app.shuttle;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
class AccountService {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;

    AccountService(JdbcTemplate db, PasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    @Transactional
    public AuthService.Account create(String username, String password, String role, String actor) {
        if (!username.matches("[a-zA-Z0-9._-]{3,80}") ||
            password.getBytes(StandardCharsets.UTF_8).length < 12 ||
            password.getBytes(StandardCharsets.UTF_8).length > 72 ||
            !List.of("PASSENGER", "OBSERVER", "INSPECTOR").contains(role)) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        String id = TransitService.id();
        try {
            db.update("INSERT INTO accounts(id, username, password_hash, account_role) VALUES (?, ?, ?, ?)",
                id, username, passwords.encode(password), role);
        } catch (DataIntegrityViolationException duplicate) {
            throw TransitService.conflict();
        }
        db.update("INSERT INTO audit_events(id, actor_id, event_type, resource_id, created_at) VALUES (?, ?, ?, ?, ?)",
            TransitService.id(), actor, "ACCOUNT_CREATED", id, TransitService.now());
        return new AuthService.Account(id, username, role);
    }

    record AccountState(String id, String username, String role, boolean enabled) {}

    List<AccountState> list() {
        return db.query("SELECT id, username, account_role, enabled FROM accounts ORDER BY username",
            (r, n) -> new AccountState(r.getString(1), r.getString(2), r.getString(3), r.getBoolean(4)));
    }

    private AccountState lock(String id) {
        return db.query("SELECT id, username, account_role, enabled FROM accounts WHERE id=? FOR UPDATE",
            (r, n) -> new AccountState(r.getString(1), r.getString(2), r.getString(3), r.getBoolean(4)), id)
            .stream().findFirst().orElseThrow(() -> new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
    }

    private void revoke(String id, String actor, String event) {
        db.update("DELETE FROM sessions WHERE account_id=?", id);
        db.update("INSERT INTO audit_events(id, actor_id, event_type, resource_id, created_at) VALUES (?, ?, ?, ?, ?)",
            TransitService.id(), actor, event, id, TransitService.now());
    }

    @Transactional
    public void disable(String id, String actor) {
        AccountState account = lock(id);
        // Dispatchers cannot be created through the API. Preserve the recovery
        // operator even on installations that contain multiple dispatchers.
        if (account.role().equals("DISPATCHER")) throw TransitService.conflict();
        // An older server does not check enabled. Invalidate the hash as well so
        // a rollback cannot authenticate the disabled account with its old password.
        db.update("UPDATE accounts SET enabled=FALSE, password_hash='!disabled' WHERE id=?", id);
        revoke(id, actor, "ACCOUNT_DISABLED");
    }

    @Transactional
    public void resetPassword(String id, String password, String actor) {
        int bytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < 12 || bytes > 72) throw new ResponseStatusException(BAD_REQUEST);
        String encoded = passwords.encode(password);
        if (!lock(id).enabled()) throw TransitService.conflict();
        db.update("UPDATE accounts SET password_hash=? WHERE id=?", encoded, id);
        revoke(id, actor, "ACCOUNT_PASSWORD_RESET");
    }

    List<AuthService.Account> inspectors() {
        return db.query("SELECT id, username, account_role FROM accounts WHERE account_role='INSPECTOR' AND enabled=TRUE ORDER BY username",
            (r, n) -> new AuthService.Account(r.getString(1), r.getString(2), r.getString(3)));
    }
}

// Explicit opt-in for the first dispatcher on an empty installation. Existing accounts are never changed.
@Component
@Profile("!demo")
class DispatcherBootstrap implements CommandLineRunner {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final String username;
    private final String password;

    DispatcherBootstrap(JdbcTemplate db, PasswordEncoder passwords,
                        @Value("${SHUTTLE_BOOTSTRAP_USERNAME:}") String username,
                        @Value("${SHUTTLE_BOOTSTRAP_PASSWORD:}") String password) {
        this.db = db; this.passwords = passwords; this.username = username; this.password = password;
    }

    @Override
    public void run(String... args) {
        if (username.isEmpty() && password.isEmpty()) return;
        int bytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (!username.matches("[a-zA-Z0-9._-]{3,80}") || bytes < 12 || bytes > 72)
            throw new IllegalStateException("Invalid dispatcher bootstrap configuration");
        if (db.queryForObject("SELECT COUNT(*) FROM accounts", Integer.class) != 0)
            throw new IllegalStateException("Bootstrap requires an empty accounts table; remove bootstrap settings");
        db.update("INSERT INTO accounts(id, username, password_hash, account_role) VALUES (?, ?, ?, 'DISPATCHER')",
            TransitService.id(), username, passwords.encode(password));
    }
}
