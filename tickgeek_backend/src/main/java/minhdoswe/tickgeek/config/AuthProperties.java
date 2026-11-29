package minhdoswe.tickgeek.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("tickgeek.auth")
public record AuthProperties(
        Duration codeTtl,
        Limits limits,
        Verification verification,
        String codeSecret) {

    public static final int MIN_SECRET_BYTES = 32;
    /** Matches the V1 CHECK attempt_count BETWEEN 0 AND 5 (specs/003-validate-code/research.md R5). */
    public static final int MAX_WRONG_TRIES_CEILING = 5;

    public AuthProperties {
        requireStrongSecret("tickgeek.auth.code-secret", codeSecret);
        requireWrongTriesInRange(verification);
    }

    public long codeValidMinutes() {
        return codeTtl.toMinutes();
    }

    static void requireStrongSecret(String name, String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(name + " must be at least " + MIN_SECRET_BYTES + " bytes");
        }
    }

    private static void requireWrongTriesInRange(Verification verification) {
        if (verification == null || verification.maxWrongTries() < 1
                || verification.maxWrongTries() > MAX_WRONG_TRIES_CEILING) {
            throw new IllegalStateException(
                    "tickgeek.auth.verification.max-wrong-tries must be between 1 and " + MAX_WRONG_TRIES_CEILING);
        }
    }

    public record Limits(
            Duration window,
            Duration resendCooldown,
            int perEmailPerHour,
            int perSourcePerHour,
            int globalPerHour) {
    }

    public record Verification(int maxWrongTries) {
    }
}
