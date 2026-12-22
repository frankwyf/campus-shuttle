package app.shuttle;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
class AuthService {
    record Account(String id, String username, String role) {}
    record Login(String token, Account account, long expiresAt) {}

    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final SecureRandom random = new SecureRandom();
    private final RuntimeBudget budget;
    private final String dummyHash;
    private final TransactionTemplate transactions;

    AuthService(JdbcTemplate db, PasswordEncoder passwords, TransactionTemplate transactions, RuntimeBudget budget) {
        this.db = db;
        this.passwords = passwords;
        this.transactions = transactions;
        this.budget = budget;
        this.dummyHash = passwords.encode(randomToken());
    }

    Login login(String username, String password, String address) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw new ResponseStatusException(UNAUTHORIZED);
        budget.loginAttempt(address);
        return budget.login(() -> authenticate(username, password));
    }

    private Login authenticate(String username, String password) {
        long now = Instant.now().getEpochSecond();
        var rows = db.query("SELECT id, username, account_role, password_hash FROM accounts WHERE username = ? AND enabled=TRUE",
            (rs, n) -> new Object[] { new Account(rs.getString(1), rs.getString(2), rs.getString(3)), rs.getString(4) }, username);
        String hash = rows.isEmpty() ? dummyHash : (String) rows.getFirst()[1];
        if (!passwords.matches(password, hash) || rows.isEmpty()) throw new ResponseStatusException(UNAUTHORIZED);
        Account account = (Account) rows.getFirst()[0];
        // Serialize session creation with password changes and disabling. Recheck the
        // hash after BCrypt, which can run concurrently with an account change.
        Login login = transactions.execute(status -> {
            var current = db.query("SELECT password_hash, enabled FROM accounts WHERE id=? FOR UPDATE",
                (rs, n) -> new Object[] { rs.getString(1), rs.getBoolean(2) }, account.id());
            if (current.isEmpty() || !(boolean) current.getFirst()[1] || !hash.equals(current.getFirst()[0]))
                throw new ResponseStatusException(UNAUTHORIZED);
            String token = randomToken();
            long expiry = Instant.now().getEpochSecond() + 3600;
            db.update("INSERT INTO sessions(token_hash, account_id, expires_at) VALUES (?, ?, ?)", hash(token), account.id(), expiry);
            return new Login(token, account, expiry);
        });
        // Expired tokens have no authentication value. Bound each cleanup to keep login work small.
        try {
            long cutoff = Instant.now().getEpochSecond();
            var expired = db.query("SELECT token_hash FROM sessions WHERE expires_at<=? ORDER BY expires_at LIMIT 100",
                (r,n) -> r.getString(1), cutoff);
            if (!expired.isEmpty()) {
                String placeholders = String.join(",", java.util.Collections.nCopies(expired.size(), "?"));
                var args = new java.util.ArrayList<Object>();
                args.add(cutoff); args.addAll(expired);
                db.update("DELETE FROM sessions WHERE expires_at<=? AND token_hash IN (" + placeholders + ")", args.toArray());
            }
        } catch (org.springframework.dao.DataAccessException unavailable) {
            org.slf4j.LoggerFactory.getLogger(AuthService.class).warn("Expired session cleanup failed");
        }
        return login;
    }

    Optional<Account> resolve(String token) {
        return db.query("SELECT a.id, a.username, a.account_role FROM sessions s JOIN accounts a ON a.id=s.account_id WHERE s.token_hash=? AND s.expires_at>? AND a.enabled=TRUE",
            (rs, n) -> new Account(rs.getString(1), rs.getString(2), rs.getString(3)),
            hash(token), Instant.now().getEpochSecond()).stream().findFirst();
    }

    void logout(String token) {
        db.update("DELETE FROM sessions WHERE token_hash=?", hash(token));
    }

    String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
