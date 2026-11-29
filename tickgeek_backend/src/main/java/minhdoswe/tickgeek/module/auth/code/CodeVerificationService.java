package minhdoswe.tickgeek.module.auth.code;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import minhdoswe.tickgeek.common.EmailAddress;
import minhdoswe.tickgeek.config.AuthProperties;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.registration.RegistrationStarter;
import minhdoswe.tickgeek.module.auth.signin.SignInIssuer;
import minhdoswe.tickgeek.module.auth.user.UserRepository;

/**
 * Checks a code under the email's lock, then signs the account in or starts a registration
 * (specs/003-validate-code/research.md R2, R3, R9). Refusals commit their wrong-try count (R4) and
 * never look up the account, so known and unknown emails are refused alike (spec SC-005).
 */
@Service
public class CodeVerificationService {

    private final EmailLock emailLock;
    private final VerificationCodeRepository codes;
    private final CodeHasher hasher;
    private final UserRepository users;
    private final SignInIssuer signIns;
    private final RegistrationStarter registrations;
    private final Clock clock;
    private final AuthProperties properties;

    public CodeVerificationService(EmailLock emailLock, VerificationCodeRepository codes, CodeHasher hasher,
            UserRepository users, SignInIssuer signIns, RegistrationStarter registrations, Clock clock,
            AuthProperties properties) {
        this.emailLock = emailLock;
        this.codes = codes;
        this.hasher = hasher;
        this.users = users;
        this.signIns = signIns;
        this.registrations = registrations;
        this.clock = clock;
        this.properties = properties;
    }

    @Transactional(noRollbackFor = CodeRejectedException.class)
    public CodeVerificationResponse verify(String email, String code) {
        String normalizedEmail = EmailAddress.normalize(email);
        emailLock.lockOrRefuse(normalizedEmail);
        Instant now = clock.instant();
        Optional<VerificationCode> live = codes.findLiveByEmail(normalizedEmail);
        // Hashed even when no code exists, so no refusal is noticeably faster than another.
        String submittedHash = hasher.hash(normalizedEmail, code);
        VerificationCode accepted = live.orElseThrow(CodeRejectedException::invalidCode);
        requireCorrect(accepted, submittedHash, now);


        
        accepted.markUsed(now);
        return outcomeFor(normalizedEmail, now);
    }

    /** The research R3 table: expired → refused as is; not yet live or wrong → a counted wrong try. */
    private void requireCorrect(VerificationCode live, String submittedHash, Instant now) {
        if (live.getStatus() == CodeStatus.ACTIVE && live.isExpiredAt(now)) {
            throw CodeRejectedException.invalidCode();
        }
        if (live.getStatus() == CodeStatus.PENDING || !matches(live.getCodeHmac(), submittedHash)) {
            throw wrongTry(live);
        }
    }

    private CodeRejectedException wrongTry(VerificationCode live) {
        boolean usedUp = live.recordWrongTry(properties.verification().maxWrongTries());
        return usedUp ? CodeRejectedException.attemptsExceeded() : CodeRejectedException.invalidCode();
    }

    private static boolean matches(String storedHash, String submittedHash) {
        return MessageDigest.isEqual(
                storedHash.getBytes(StandardCharsets.UTF_8), submittedHash.getBytes(StandardCharsets.UTF_8));
    }

    private CodeVerificationResponse outcomeFor(String email, Instant now) {
        return users.findByEmail(email)
                .<CodeVerificationResponse>map(user -> signIns.issue(user, now))
                .orElseGet(() -> registrations.start(email, now));
    }
}
