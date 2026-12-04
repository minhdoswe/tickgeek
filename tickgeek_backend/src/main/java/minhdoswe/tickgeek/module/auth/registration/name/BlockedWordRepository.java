package minhdoswe.tickgeek.module.auth.registration.name;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * The blocked-word table, read on every name submit with no cache, so a change applies to the next
 * name (specs/004-complete-registration/research.md R10).
 */
@Repository
public class BlockedWordRepository {

    private static final String ANY_BLOCKED =
            "SELECT EXISTS (SELECT 1 FROM blocked_name_words WHERE word IN (:words))";

    private final NamedParameterJdbcTemplate jdbc;

    public BlockedWordRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** True if any of the lower-case words is blocked. */
    public boolean anyBlocked(List<String> words) {
        if (words.isEmpty()) {
            return false;
        }
        return Boolean.TRUE.equals(jdbc.queryForObject(ANY_BLOCKED, Map.of("words", words), Boolean.class));
    }
}
