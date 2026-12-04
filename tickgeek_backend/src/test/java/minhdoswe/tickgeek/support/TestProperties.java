package minhdoswe.tickgeek.support;

import java.time.Duration;

import minhdoswe.tickgeek.config.AuthProperties;
import minhdoswe.tickgeek.config.EmailProperties;
import minhdoswe.tickgeek.config.RegistrationProperties;
import minhdoswe.tickgeek.config.TokenProperties;

/** The production defaults from application.yaml, for unit tests. */
public final class TestProperties {

    private TestProperties() {
    }

    public static AuthProperties auth() {
        return auth(5);
    }

    public static AuthProperties auth(int maxWrongTries) {
        return new AuthProperties(
                Duration.ofMinutes(10),
                new AuthProperties.Limits(Duration.ofHours(1), Duration.ofSeconds(60), 5, 20, 1000),
                new AuthProperties.Verification(maxWrongTries),
                AbstractIntegrationTest.CODE_SECRET);
    }

    public static TokenProperties tokens() {
        return new TokenProperties(Duration.ofMinutes(10), Duration.ofDays(7), Duration.ofMinutes(30),
                Duration.ofSeconds(30), AbstractIntegrationTest.JWT_SECRET);
    }

    public static RegistrationProperties registration() {
        return new RegistrationProperties(50);
    }

    public static EmailProperties email() {
        return new EmailProperties(5, Duration.ofSeconds(5), Duration.ofMinutes(1), Duration.ofMinutes(1));
    }
}
