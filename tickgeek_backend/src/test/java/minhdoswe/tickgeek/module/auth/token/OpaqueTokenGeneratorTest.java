package minhdoswe.tickgeek.module.auth.token;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpaqueTokenGeneratorTest {

    private final OpaqueTokenGenerator generator = new OpaqueTokenGenerator();

    /**
     * Proves tokens are long, URL-safe and different each time, so they fit in a cookie and can't
     * be guessed or repeated.
     * <p>
     * Cases: 43 characters of base64url without padding; two calls differ
     * (specs/003-validate-code/research.md R7).
     */
    @Test
    void makesLongUrlSafeUniqueTokens() {
        // When: two tokens are made
        String first = generator.next();
        String second = generator.next();

        // Then: both are 43 URL-safe characters, and they differ
        assertThat(first).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(second).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(first).isNotEqualTo(second);
    }
}
