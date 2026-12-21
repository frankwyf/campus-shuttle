package app.shuttle;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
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
    private record Attempts(long until, int count) {}

    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final SecureRandom random = new SecureRandom();
    private final ConcurrentHashMap<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final String dummyHash;
    private final TransactionTemplate transactions;

    AuthService(JdbcTemplate db, PasswordEncoder passwords, TransactionTemplate transactions) {
        this.db = db;
        this.passwords = passwords;
        this.transactions = transactions;
        this.dummyHash = passwords.encode(randomToken());
    }

    synchronized Login login(String username, String password, String address) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw new ResponseStatusException(UNAUTHORIZED);
        long now = Instant.now().getEpochSecond();
        attempts.entrySet().removeIf(entry -> entry.getValue().until() <= now);
        Attempts previous = attempts.get(address);
        if (previous != null && previous.count() >= 10) throw new ResponseStatusException(TOO_MANY_REQUESTS);
        if (attempts.size() >= 10000 && previous == null) throw new ResponseStatusException(TOO_MANY_REQUESTS);
        attempts.put(address, new Attempts(previous == null ? now + 60 : previous.until(),
            previous == null ? 1 : previous.count() + 1));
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
            db.update("DELETE FROM sessions WHERE expires_at <= ?", now);
            db.update("INSERT INTO sessions(token_hash, account_id, expires_at) VALUES (?, ?, ?)", hash(token), account.id(), expiry);
            return new Login(token, account, expiry);
        });
        attempts.remove(address);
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
