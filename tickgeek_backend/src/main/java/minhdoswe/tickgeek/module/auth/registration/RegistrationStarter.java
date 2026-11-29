package minhdoswe.tickgeek.module.auth.registration;

import java.time.Instant;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import minhdoswe.tickgeek.config.TokenProperties;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.token.OpaqueTokenGenerator;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;

/**
 * Records a pending registration for a verified email with no account. Earlier ones for that email
 * stop working, so at most one is valid (specs/003-validate-code/research.md R8; spec FR-010).
 */
@Component
public class RegistrationStarter {

    private final PendingRegistrationRepository registrations;
    private final OpaqueTokenGenerator generator;
    private final TokenHasher hasher;
    private final TokenProperties properties;

    public RegistrationStarter(PendingRegistrationRepository registrations, OpaqueTokenGenerator generator,
            TokenHasher hasher, TokenProperties properties) {
        this.registrations = registrations;
        this.generator = generator;
        this.hasher = hasher;
        this.properties = properties;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public CodeVerificationResponse.RegistrationRequired start(String email, Instant now) {
        registrations.replaceActive(email);
        String token = generator.next();
        Instant expiresAt = now.plus(properties.registrationTtl());
        registrations.save(PendingRegistration.active(email, hasher.hash(token), now, expiresAt));
        return new CodeVerificationResponse.RegistrationRequired(email, token, expiresAt);
    }
}
