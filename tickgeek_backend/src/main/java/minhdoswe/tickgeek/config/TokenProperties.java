package minhdoswe.tickgeek.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Token lifetimes and the access-token signing secret (specs/003-validate-code/research.md R13). */
@ConfigurationProperties("tickgeek.auth.tokens")
public record TokenProperties(
        Duration accessTtl,
        Duration refreshTtl,
        Duration registrationTtl,
        String jwtSecret) {

    public TokenProperties {
        AuthProperties.requireStrongSecret("tickgeek.auth.tokens.jwt-secret", jwtSecret);
    }
}
