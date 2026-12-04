package minhdoswe.tickgeek.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings for the name step (specs/004-complete-registration/research.md R9, R15). */
@ConfigurationProperties("tickgeek.auth.registration")
public record RegistrationProperties(int nameMaxLength) {

    public RegistrationProperties {
        if (nameMaxLength < 1) {
            throw new IllegalStateException("tickgeek.auth.registration.name-max-length must be at least 1");
        }
    }
}
