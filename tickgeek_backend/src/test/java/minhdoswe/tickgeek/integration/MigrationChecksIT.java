package minhdoswe.tickgeek.integration;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import minhdoswe.tickgeek.support.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The V7 and V8 rules that live in the database (specs/004-complete-registration/data-model.md). */
class MigrationChecksIT extends AbstractIntegrationTest {

    /**
     * Proves a blocked word can only be stored in the form names are compared in.
     * <p>
     * Cases: "Admin" (upper case) and "bo-x" (a separator) → refused by the CHECK; "admin" → stored.
     */
    @Test
    void blockedWordsAreSingleLowerCaseWords() {
        // When / Then: an upper-case word and a word with a hyphen are refused
        assertThatThrownBy(() -> jdbc.update("INSERT INTO blocked_name_words (word) VALUES ('Admin')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO blocked_name_words (word) VALUES ('bo-x')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // When / Then: a lower-case single word is stored
        assertThat(jdbc.update("INSERT INTO blocked_name_words (word) VALUES ('admin')")).isEqualTo(1);
    }

    /**
     * Proves rows inserted by the previous backend, which doesn't know chain_id, still get a chain,
     * one per row.
     * <p>
     * Cases: two refresh rows inserted without chain_id → both have a chain, and they differ
     * (specs/004-complete-registration/research.md R5).
     */
    @Test
    void rowsWithoutAChainGetTheirOwn() {
        // Given: an account
        UUID user = UUID.fromString("0193f0b2-0000-7000-8000-000000000001");
        jdbc.update("INSERT INTO users (id, email, first_name, last_name) VALUES (?, 'ana@x.com', 'Ana', 'Nguyen')",
                user);

        // When: two rows are inserted the way the previous backend did
        for (String hash : new String[] {"h1", "h2"}) {
            jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, created_at, expires_at) "
                    + "VALUES (?, ?, now(), now() + interval '7 days')", user, hash);
        }

        // Then: each has its own chain
        assertThat(count("SELECT count(DISTINCT chain_id) FROM refresh_tokens WHERE chain_id IS NOT NULL"))
                .isEqualTo(2);
    }
}
