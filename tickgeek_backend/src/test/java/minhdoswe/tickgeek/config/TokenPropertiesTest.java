package minhdoswe.tickgeek.config;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenPropertiesTest {

    private static final String WEAK = "x".repeat(AuthProperties.MIN_SECRET_BYTES - 1);

    /**
     * Proves the app refuses to start with a weak or missing JWT secret, so access tokens can't be
     * forged by guessing the signing key.
     * <p>
     * Cases: 31-byte secret → startup error; no secret → startup error
     * (specs/003-validate-code/research.md R6).
     */
    @Test
    void rejectsShortSecrets() {
        // When / Then: a 31-byte secret is rejected
        assertThatThrownBy(() -> properties(WEAK)).hasMessageContaining("jwt-secret");
        // When / Then: a missing secret is rejected
        assertThatThrownBy(() -> properties(null)).hasMessageContaining("jwt-secret");
    }

    private static TokenProperties properties(String jwtSecret) {
        return new TokenProperties(Duration.ofMinutes(10), Duration.ofDays(7), Duration.ofMinutes(30), jwtSecret);
    }
}
