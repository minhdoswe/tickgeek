package minhdoswe.tickgeek.config;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenPropertiesTest {

    private static final String WEAK = "x".repeat(AuthProperties.MIN_SECRET_BYTES - 1);
    private static final String STRONG = "x".repeat(AuthProperties.MIN_SECRET_BYTES);
    private static final Duration ACCESS_TTL = Duration.ofMinutes(10);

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
        assertThatThrownBy(() -> properties(Duration.ofSeconds(30), WEAK)).hasMessageContaining("jwt-secret");
        // When / Then: a missing secret is rejected
        assertThatThrownBy(() -> properties(Duration.ofSeconds(30), null)).hasMessageContaining("jwt-secret");
    }

    /**
     * Proves the app refuses to start with a reuse grace that would keep replaced refresh tokens
     * working too long, or not at all.
     * <p>
     * Cases: 0, negative and equal to the access TTL → startup error; 30 s with a 10-minute access
     * TTL → accepted (specs/004-complete-registration/research.md R4, R15).
     */
    @Test
    void keepsTheReuseGraceShorterThanTheAccessToken() {
        // When / Then: no grace, a negative grace and a grace as long as the access token are rejected
        assertThatThrownBy(() -> properties(Duration.ZERO, STRONG)).hasMessageContaining("refresh-reuse-grace");
        assertThatThrownBy(() -> properties(Duration.ofSeconds(-1), STRONG))
                .hasMessageContaining("refresh-reuse-grace");
        assertThatThrownBy(() -> properties(ACCESS_TTL, STRONG)).hasMessageContaining("refresh-reuse-grace");
        // When / Then: the default is accepted
        assertThat(properties(Duration.ofSeconds(30), STRONG).refreshReuseGrace()).isEqualTo(Duration.ofSeconds(30));
    }

    private static TokenProperties properties(Duration grace, String jwtSecret) {
        return new TokenProperties(ACCESS_TTL, Duration.ofDays(7), Duration.ofMinutes(30), grace, jwtSecret);
    }
}
