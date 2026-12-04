package minhdoswe.tickgeek.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Token lifetimes, the refresh-token reuse grace and the access-token signing secret
 * (specs/003-validate-code/research.md R13, specs/004-complete-registration/research.md R4).
 */
@ConfigurationProperties("tickgeek.auth.tokens")
public record TokenProperties(
        Duration accessTtl,
        Duration refreshTtl,
        Duration registrationTtl,
        Duration refreshReuseGrace,
        String jwtSecret) {

    public TokenProperties {
        AuthProperties.requireStrongSecret("tickgeek.auth.tokens.jwt-secret", jwtSecret);
        requireGraceShorterThanAccess(refreshReuseGrace, accessTtl);
    }

    private static void requireGraceShorterThanAccess(Duration grace, Duration accessTtl) {
        if (grace == null || grace.isNegative() || grace.isZero()
                || accessTtl == null || grace.compareTo(accessTtl) >= 0) {
            throw new IllegalStateException(
                    "tickgeek.auth.tokens.refresh-reuse-grace must be positive and shorter than access-ttl");
        }
    }
}
