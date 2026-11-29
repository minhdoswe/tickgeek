package minhdoswe.tickgeek.module.auth.code;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import minhdoswe.tickgeek.config.AuthProperties;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.limit.CodeRequestContext;
import minhdoswe.tickgeek.module.auth.registration.RegistrationStarter;
import minhdoswe.tickgeek.module.auth.signin.SignInIssuer;
import minhdoswe.tickgeek.module.auth.user.User;
import minhdoswe.tickgeek.module.auth.user.UserRepository;
import minhdoswe.tickgeek.support.MutableClock;
import minhdoswe.tickgeek.support.TestProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CodeVerificationServiceTest {

    private static final String EMAIL = "ana@example.com";
    private static final String CODE = "482913";
    private static final String WRONG_CODE = "000000";
    private static final UUID OUTBOX_ID = UUID.fromString("019a7a2c-0000-7000-8000-000000000009");

    private final EmailLock emailLock = mock(EmailLock.class);
    private final VerificationCodeRepository codes = mock(VerificationCodeRepository.class);
    private final CodeHasher hasher = spy(new CodeHasher(TestProperties.auth()));
    private final UserRepository users = mock(UserRepository.class);
    private final SignInIssuer signIns = mock(SignInIssuer.class);
    private final RegistrationStarter registrations = mock(RegistrationStarter.class);
    private final MutableClock clock = new MutableClock();
    private final User user = mock(User.class);
    private final CodeVerificationResponse.SignedIn signedIn =
            new CodeVerificationResponse.SignedIn("jwt", Instant.EPOCH, "refresh", Instant.EPOCH);
    private final CodeVerificationResponse.RegistrationRequired registrationRequired =
            new CodeVerificationResponse.RegistrationRequired(EMAIL, "registration", Instant.EPOCH);
    private CodeVerificationService service;

    @BeforeEach
    void setUp() {
        service = service(TestProperties.auth());
        when(signIns.issue(any(), any())).thenReturn(signedIn);
        when(registrations.start(anyString(), any())).thenReturn(registrationRequired);
    }

    /**
     * Proves a correct code for a known account takes the lock first, uses the code up and signs
     * the account in, so two checks can't race and the code can't be used twice.
     * <p>
     * Cases: live ACTIVE code, right digits, account exists → lock, then code lookup, then account
     * lookup; code USED with used_at = now; SignInIssuer's answer returned; the email is normalized
     * first (specs/003-validate-code/research.md R2, R3, R9).
     */
    @Test
    void correctCodeSignsAKnownAccountIn() {
        // Given: a live code for the email and an account
        VerificationCode code = activeCode(clock.instant().plus(Duration.ofMinutes(10)));
        when(codes.findLiveByEmail(EMAIL)).thenReturn(Optional.of(code));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));

        // When: the right code is checked, with the email typed in another case and with spaces
        CodeVerificationResponse response = service.verify(" Ana@Example.com ", CODE);

        // Then: the account is signed in and the code is used up
        assertThat(response).isSameAs(signedIn);
        assertThat(code.getStatus()).isEqualTo(CodeStatus.USED);
        assertThat(code.getUsedAt()).isEqualTo(clock.instant());
        // Then: lock, code lookup and account lookup ran in this order, with the normalized email
        InOrder order = inOrder(emailLock, codes, users, signIns);
        order.verify(emailLock).lockOrRefuse(EMAIL);
        order.verify(codes).findLiveByEmail(EMAIL);
        order.verify(users).findByEmail(EMAIL);
        order.verify(signIns).issue(user, clock.instant());
        verifyNoInteractions(registrations);
    }

    /**
     * Proves a correct code for an email with no account starts a registration instead of
     * creating an account.
     * <p>
     * Cases: live code, right digits, no account → RegistrationStarter.start(email, now);
     * SignInIssuer not called (specs/003-validate-code/research.md R9; spec FR-009).
     */
    @Test
    void correctCodeForUnknownEmailStartsARegistration() {
        // Given: a live code and no account
        when(codes.findLiveByEmail(EMAIL)).thenReturn(Optional.of(activeCode(clock.instant().plusSeconds(60))));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());

        // When: the right code is checked
        CodeVerificationResponse response = service.verify(EMAIL, CODE);

        // Then: a registration is started, and nobody is signed in
        assertThat(response).isSameAs(registrationRequired);
        verify(registrations).start(EMAIL, clock.instant());
        verify(signIns, never()).issue(any(), any());
    }

    /**
     * Proves an email with no live code is refused like a wrong code and still pays the cost of
     * hashing, so the answer and its timing reveal nothing.
     * <p>
     * Cases: no live code → INVALID_CODE; the code is hashed once; no account lookup
     * (specs/003-validate-code/research.md R3; spec SC-005).
     */
    @Test
    void noLiveCodeIsRefused() {
        // Given: no live code
        when(codes.findLiveByEmail(EMAIL)).thenReturn(Optional.empty());

        // When / Then: the check is refused as an invalid code
        assertRejected(CODE, CodeRejectedException.INVALID_CODE);
        // Then: the submitted code was still hashed, and no account was looked up
        verify(hasher, times(1)).hash(EMAIL, CODE);
        verifyNoInteractions(users, signIns, registrations);
    }

    /**
     * Proves a check that can't get the email's lock does nothing else, so it can't read or count
     * tries while another check for that email is running.
     * <p>
     * Cases: lockOrRefuse throws TooManyRequestsException → the same exception; no code lookup.
     */
    @Test
    void lockRefusalStopsTheCheck() {
        // Given: the email lock refuses
        TooManyRequestsException refused = TooManyRequestsException.generic();
        doThrow(refused).when(emailLock).lockOrRefuse(EMAIL);

        // When / Then: the refusal reaches the caller and nothing else runs
        assertThatThrownBy(() -> service.verify(EMAIL, CODE)).isSameAs(refused);
        verifyNoInteractions(codes, users, signIns, registrations);
    }

    /**
     * Proves an expired code is refused without counting a try, so the user is told the same thing
     * as for a wrong code and the expired code isn't changed.
     * <p>
     * Cases: expires_at = now and expires_at < now → INVALID_CODE; attempt count 0; still ACTIVE
     * (specs/003-validate-code/research.md R3; spec US5 scenario 3).
     */
    @Test
    void expiredCodeIsRefusedWithoutCountingATry() {
        for (Instant expiresAt : new Instant[] {clock.instant(), clock.instant().minusSeconds(1)}) {
            // Given: a code that expires now or expired a second ago
            VerificationCode code = activeCode(expiresAt);
            when(codes.findLiveByEmail(EMAIL)).thenReturn(Optional.of(code));

            // When / Then: even the right digits are refused
            assertRejected(CODE, CodeRejectedException.INVALID_CODE);
            // Then: nothing about the code changed
            assertThat(code.getAttemptCount()).isZero();
            assertThat(code.getStatus()).isEqualTo(CodeStatus.ACTIVE);
        }
        verifyNoInteractions(users);
    }

    /**
     * Proves a code whose email hasn't been accepted yet can't be used, and that trying counts,
     * so guessing can't start before the code is live.
     * <p>
     * Cases: PENDING code with the right digits → INVALID_CODE, attempt count 1
     * (spec Edge Cases, "Code submitted before its email was accepted").
     */
    @Test
    void pendingCodeCountsAsAWrongTry() {
        // Given: a code still waiting for its email to be accepted
        VerificationCode code = pendingCode();
        when(codes.findLiveByEmail(EMAIL)).thenReturn(Optional.of(code));

        // When / Then: the right digits are refused and counted
        assertRejected(CODE, CodeRejectedException.INVALID_CODE);
        assertThat(code.getAttemptCount()).isEqualTo(1);
        assertThat(code.getStatus()).isEqualTo(CodeStatus.PENDING);
    }

    /**
     * Proves wrong codes are counted and the last allowed one invalidates the code, so a 6-digit
     * code can't be brute-forced.
     * <p>
     * Cases: wrong tries 1–4 → INVALID_CODE with counts 1–4; the 5th → CODE_ATTEMPTS_EXCEEDED and
     * INVALIDATED; no account looked up (specs/003-validate-code/research.md R3; spec FR-006).
     */
    @Test
    void fifthWrongTryInvalidatesTheCode() {
        // Given: a live code
        VerificationCode code = activeCode(clock.instant().plus(Duration.ofMinutes(10)));
        when(codes.findLiveByEmail(EMAIL)).thenReturn(Optional.of(code));

        // When / Then: wrong tries 1–4 are refused as incorrect and counted
        for (int tries = 1; tries <= 4; tries++) {
            assertRejected(WRONG_CODE, CodeRejectedException.INVALID_CODE);
            assertThat(code.getAttemptCount()).isEqualTo(tries);
            assertThat(code.getStatus()).isEqualTo(CodeStatus.ACTIVE);
        }
        // When / Then: the 5th wrong try uses the code up
        assertRejected(WRONG_CODE, CodeRejectedException.ATTEMPTS_EXCEEDED);
        assertThat(code.getStatus()).isEqualTo(CodeStatus.INVALIDATED);
        verifyNoInteractions(users);
    }

    /**
     * Proves the configured limit is the one used, not a fixed 5.
     * <p>
     * Cases: max-wrong-tries = 3 → the 3rd wrong try → CODE_ATTEMPTS_EXCEEDED (spec FR-006).
     */
    @Test
    void usesTheConfiguredLimit() {
        // Given: a limit of 3 and a live code
        service = service(TestProperties.auth(3));
        VerificationCode code = activeCode(clock.instant().plus(Duration.ofMinutes(10)));
        when(codes.findLiveByEmail(EMAIL)).thenReturn(Optional.of(code));

        // When / Then: tries 1–2 are incorrect, the 3rd uses the code up
        assertRejected(WRONG_CODE, CodeRejectedException.INVALID_CODE);
        assertRejected(WRONG_CODE, CodeRejectedException.INVALID_CODE);
        assertRejected(WRONG_CODE, CodeRejectedException.ATTEMPTS_EXCEEDED);
        assertThat(code.getStatus()).isEqualTo(CodeStatus.INVALIDATED);
    }

    private CodeVerificationService service(AuthProperties properties) {
        return new CodeVerificationService(emailLock, codes, hasher, users, signIns, registrations, clock, properties);
    }

    private void assertRejected(String code, String error) {
        assertThatThrownBy(() -> service.verify(EMAIL, code))
                .isInstanceOfSatisfying(CodeRejectedException.class,
                        exception -> assertThat(exception.error()).isEqualTo(error));
    }

    private VerificationCode pendingCode() {
        String hmac = new CodeHasher(TestProperties.auth()).hash(EMAIL, CODE);
        return VerificationCode.pending(new CodeRequestContext(EMAIL, "1.2.3.4", clock.instant()), hmac, OUTBOX_ID);
    }

    private VerificationCode activeCode(Instant expiresAt) {
        VerificationCode code = pendingCode();
        ReflectionTestUtils.setField(code, "status", CodeStatus.ACTIVE);
        ReflectionTestUtils.setField(code, "expiresAt", expiresAt);
        return code;
    }
}
