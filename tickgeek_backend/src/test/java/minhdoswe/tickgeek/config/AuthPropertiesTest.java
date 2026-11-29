package minhdoswe.tickgeek.config;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthPropertiesTest {

    private static final String WEAK = "x".repeat(AuthProperties.MIN_SECRET_BYTES - 1);
    private static final String STRONG = "x".repeat(AuthProperties.MIN_SECRET_BYTES);

    /**
     * Proves the app refuses to start with a weak or missing code secret, so someone holding a
     * leaked database can't brute-force the key and recover the codes.
     * <p>
     * Cases: 31-byte secret → startup error; no secret → startup error
     * (specs/001-request-code/research.md R3; tickgeek_backend/docs/deployment.md).
     */
    @Test
    void rejectsShortSecrets() {
        // When / Then: a 31-byte secret is rejected
        assertThatThrownBy(() -> properties(WEAK, 5)).hasMessageContaining("code-secret");
        // When / Then: a missing secret is rejected
        assertThatThrownBy(() -> properties(null, 5)).hasMessageContaining("code-secret");
    }

    /**
     * Proves the app refuses to start with a wrong-try limit the database can't store, so a bad
     * config fails at startup instead of at the 6th wrong try.
     * <p>
     * Cases: 0 and 6 → startup error; 1 and 5 → accepted
     * (specs/003-validate-code/research.md R5).
     */
    @Test
    void keepsTheWrongTryLimitWithinTheDatabaseCheck() {
        // When / Then: limits outside 1–5 are rejected
        assertThatThrownBy(() -> properties(STRONG, 0)).hasMessageContaining("max-wrong-tries");
        assertThatThrownBy(() -> properties(STRONG, 6)).hasMessageContaining("max-wrong-tries");
        // When / Then: the edges of the range are accepted
        assertThat(properties(STRONG, 1).verification().maxWrongTries()).isEqualTo(1);
        assertThat(properties(STRONG, 5).verification().maxWrongTries()).isEqualTo(5);
    }

    private static AuthProperties properties(String codeSecret, int maxWrongTries) {
        return new AuthProperties(
                Duration.ofMinutes(10), null, new AuthProperties.Verification(maxWrongTries), codeSecret);
    }
}
