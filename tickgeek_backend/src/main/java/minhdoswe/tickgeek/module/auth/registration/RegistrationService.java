package minhdoswe.tickgeek.module.auth.registration;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import minhdoswe.tickgeek.module.auth.code.EmailLock;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.dto.RegistrationLookupResponse;
import minhdoswe.tickgeek.module.auth.registration.name.CheckedNames;
import minhdoswe.tickgeek.module.auth.registration.name.NameRules;
import minhdoswe.tickgeek.module.auth.signin.SignInIssuer;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.module.auth.user.User;
import minhdoswe.tickgeek.module.auth.user.UserRepository;

/**
 * The name step: checks a registration token, and turns it into an account and a sign-in
 * (specs/004-complete-registration/research.md R7, R8).
 */
@Service
public class RegistrationService {

    private final PendingRegistrationRepository registrations;
    private final UserRepository users;
    private final NameRules nameRules;
    private final EmailLock emailLock;
    private final SignInIssuer signIns;
    private final TokenHasher hasher;
    private final Clock clock;

    public RegistrationService(PendingRegistrationRepository registrations, UserRepository users, NameRules nameRules,
            EmailLock emailLock, SignInIssuer signIns, TokenHasher hasher, Clock clock) {
        this.registrations = registrations;
        this.users = users;
        this.nameRules = nameRules;
        this.emailLock = emailLock;
        this.signIns = signIns;
        this.hasher = hasher;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public RegistrationLookupResponse lookup(String token) {
        PendingRegistration registration = usable(hasher.hash(token), clock.instant());
        return new RegistrationLookupResponse(registration.getEmail(), registration.getExpiresAt());
    }

    /**
     * Creates the account and signs it in. Runs under the email's lock, shared with code checks,
     * so one token creates at most one account. If the email already has an account, signs into it
     * and ignores the names (spec FR-010a).
     */
    @Transactional
    public CodeVerificationResponse.SignedIn complete(String token, String firstName, String lastName) {
        String tokenHash = hasher.hash(token);
        String email = registrations.findEmailByTokenHash(tokenHash).orElseThrow(RegistrationExpiredException::new);
        emailLock.lockOrRefuse(email);
        Instant now = clock.instant();
        PendingRegistration registration = usable(tokenHash, now);
        return users.findByEmail(email)
                .map(existing -> signInExisting(registration, existing, now))
                .orElseGet(() -> createAndSignIn(registration, firstName, lastName, now));
    }

    private PendingRegistration usable(String tokenHash, Instant now) {
        return registrations.findByTokenHash(tokenHash)
                .filter(registration -> registration.isUsableAt(now))
                .orElseThrow(RegistrationExpiredException::new);
    }

    private CodeVerificationResponse.SignedIn signInExisting(PendingRegistration registration, User user, Instant now) {
        registration.markUsed(now);
        return signIns.issue(user, now);
    }

    private CodeVerificationResponse.SignedIn createAndSignIn(PendingRegistration registration, String firstName,
            String lastName, Instant now) {
        CheckedNames names = nameRules.check(firstName, lastName);
        User user = users.save(User.create(registration.getEmail(), names.firstName(), names.lastName()));
        registration.markUsed(now);
        return signIns.issue(user, now);
    }
}
