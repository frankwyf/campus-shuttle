package app.shuttle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class StopNames {
    record Match(int position, String text, List<String> ids) {}
    private final JdbcTemplate db;
    private final TransitService transit;
    StopNames(JdbcTemplate db, TransitService transit) { this.db = db; this.transit = transit; }

    @Transactional
    void add(String id, String language, String alias, String actor) {
        String name = alias.strip().toLowerCase(Locale.ROOT);
        if (!List.of("en", "zh-CN", "ja").contains(language) || name.isEmpty() || name.length() > 100 ||
            name.codePoints().anyMatch(Character::isISOControl)) throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        if (db.queryForObject("SELECT COUNT(*) FROM stops WHERE id=?", Integer.class, id) != 1) throw TransitService.missing();
        try { db.update("INSERT INTO stop_aliases(stop_id,language,alias) VALUES (?,?,?)", id, language, name); }
        catch (DataIntegrityViolationException duplicate) { throw TransitService.conflict(); }
        db.update("INSERT INTO audit_events(id,actor_id,event_type,resource_id,created_at) VALUES (?,?,?,?,?)",
            TransitService.id(), actor, "STOP_ALIAS_CREATED", id, TransitService.now());
    }

    private static boolean asciiWord(char c) {
        return c < 128 && (Character.isLetterOrDigit(c) || c == '_');
    }

    List<Match> match(String query, String language) {
        Map<String, HashSet<String>> names = new HashMap<>();
        for (var stop : transit.stops())
            names.computeIfAbsent(stop.name().toLowerCase(Locale.ROOT), k -> new HashSet<>()).add(stop.id());
        db.query("SELECT stop_id,alias FROM stop_aliases WHERE language=?", rs -> {
            names.computeIfAbsent(rs.getString(2).toLowerCase(Locale.ROOT), k -> new HashSet<>()).add(rs.getString(1));
        }, language);
        var candidates = new ArrayList<Match>();
        names.forEach((name, ids) -> {
            if (!name.isEmpty()) {
                int pos = query.indexOf(name);
                while (pos >= 0) {
                    boolean left = pos == 0 || !asciiWord(name.charAt(0)) || !asciiWord(query.charAt(pos-1));
                    int end = pos + name.length();
                    boolean right = end == query.length() || !asciiWord(name.charAt(name.length()-1)) || !asciiWord(query.charAt(end));
                    if (left && right) candidates.add(new Match(pos, name, ids.stream().sorted().toList()));
                    pos = query.indexOf(name, pos + name.length());
                }
            }
        });
        candidates.sort(Comparator.comparingInt(Match::position).thenComparing(
            Comparator.comparingInt((Match m) -> m.text().length()).reversed()));
        var selected = new ArrayList<Match>();
        int end = -1;
        for (var match : candidates) {
            if (match.position() >= end) {
                selected.add(match);
                end = match.position() + match.text().length();
            }
        }
        return selected;
    }
}
