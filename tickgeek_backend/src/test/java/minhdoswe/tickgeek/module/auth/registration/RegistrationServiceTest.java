package minhdoswe.tickgeek.module.auth.registration;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import minhdoswe.tickgeek.module.auth.code.EmailLock;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.dto.RegistrationLookupResponse;
import minhdoswe.tickgeek.module.auth.registration.name.CheckedNames;
import minhdoswe.tickgeek.module.auth.registration.name.NameRejectedException;
import minhdoswe.tickgeek.module.auth.registration.name.NameRules;
import minhdoswe.tickgeek.module.auth.signin.SignInIssuer;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.module.auth.user.User;
import minhdoswe.tickgeek.module.auth.user.UserRepository;
import minhdoswe.tickgeek.support.MutableClock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RegistrationServiceTest {

    private static final String EMAIL = "bo@example.com";
    private static final String TOKEN = "t".repeat(43);
    private static final CodeVerificationResponse.SignedIn SIGNED_IN = new CodeVerificationResponse.SignedIn(
            "access", Instant.EPOCH, "refresh", Instant.EPOCH);

    private final MutableClock clock = new MutableClock();
    private final TokenHasher hasher = new TokenHasher();
    private final String hash = hasher.hash(TOKEN);
    private final PendingRegistrationRepository registrations = mock(PendingRegistrationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final NameRules nameRules = mock(NameRules.class);
    private final EmailLock emailLock = mock(EmailLock.class);
    private final SignInIssuer signIns = mock(SignInIssuer.class);
    private final RegistrationService service =
            new RegistrationService(registrations, users, nameRules, emailLock, signIns, hasher, clock);

    /**
     * Proves the name page gets the email of a usable token.
     * <p>
     * Cases: ACTIVE, not expired → email and expiry (specs/004-complete-registration/research.md R7).
     */
    @Test
    void looksUpAUsableToken() {
        // Given: an active registration
        PendingRegistration registration = active();
        when(registrations.findByTokenHash(hash)).thenReturn(Optional.of(registration));

        // When / Then: its email and expiry are returned
        assertThat(service.lookup(TOKEN))
                .isEqualTo(new RegistrationLookupResponse(EMAIL, registration.getExpiresAt()));
    }

    /**
     * Proves the lookup refuses tokens that can't create an account.
     * <p>
     * Cases: unknown, USED, expired → RegistrationExpiredException (spec FR-003).
     */
    @Test
    void lookupRefusesUnusableTokens() {
        // When / Then: an unknown token is refused
        when(registrations.findByTokenHash(hash)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.lookup(TOKEN)).isInstanceOf(RegistrationExpiredException.class);
        // When / Then: a used token is refused
        PendingRegistration used = active();
        used.markUsed(clock.instant());
        when(registrations.findByTokenHash(hash)).thenReturn(Optional.of(used));
        assertThatThrownBy(() -> service.lookup(TOKEN)).isInstanceOf(RegistrationExpiredException.class);
        // When / Then: an expired token is refused
        when(registrations.findByTokenHash(hash)).thenReturn(Optional.of(active()));
        clock.advance(Duration.ofMinutes(30));
        assertThatThrownBy(() -> service.lookup(TOKEN)).isInstanceOf(RegistrationExpiredException.class);
    }

    /**
     * Proves a new account is created only after the email lock is taken and the row read again,
     * then the token is used and the account signed in.
     * <p>
     * Cases: lock → second read → names checked → user saved → USED → issue
     * (specs/004-complete-registration/research.md R8; spec FR-009).
     */
    @Test
    void createsTheAccountUnderTheLock() {
        // Given: a usable registration and valid names
        PendingRegistration registration = active();
        when(registrations.findEmailByTokenHash(hash)).thenReturn(Optional.of(EMAIL));
        when(registrations.findByTokenHash(hash)).thenReturn(Optional.of(registration));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(nameRules.check("Bo", "Nguyen")).thenReturn(new CheckedNames("Bo", "Nguyen"));
        when(users.save(any(User.class))).thenAnswer(saved -> saved.getArgument(0));
        when(signIns.issue(any(User.class), any())).thenReturn(SIGNED_IN);

        // When: the name is submitted
        CodeVerificationResponse.SignedIn signedIn = service.complete(TOKEN, "Bo", "Nguyen");

        // Then: the steps ran in order and the token was used
        assertThat(signedIn).isEqualTo(SIGNED_IN);
        InOrder order = inOrder(registrations, emailLock, nameRules, users, signIns);
        order.verify(registrations).findEmailByTokenHash(hash);
        order.verify(emailLock).lockOrRefuse(EMAIL);
        order.verify(registrations).findByTokenHash(hash);
        order.verify(nameRules).check("Bo", "Nguyen");
        order.verify(users).save(any(User.class));
        order.verify(signIns).issue(any(User.class), any());
        assertThat(registration.getStatus()).isEqualTo(PendingRegistrationStatus.USED);
        assertThat(registration.getUsedAt()).isEqualTo(clock.instant());
    }

    /**
     * Proves an email that got an account meanwhile is signed into it, and the names are ignored.
     * <p>
     * Cases: account exists → USED, issue(existing), names never checked, nothing saved (spec FR-010a).
     */
    @Test
    void signsIntoAnExistingAccount() {
        // Given: a usable registration and an account for its email
        PendingRegistration registration = active();
        User existing = User.create(EMAIL, "Ana", "Nguyen");
        when(registrations.findEmailByTokenHash(hash)).thenReturn(Optional.of(EMAIL));
        when(registrations.findByTokenHash(hash)).thenReturn(Optional.of(registration));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(existing));
        when(signIns.issue(existing, clock.instant())).thenReturn(SIGNED_IN);

        // When / Then: the existing account is signed in
        assertThat(service.complete(TOKEN, "", "")).isEqualTo(SIGNED_IN);
        verifyNoInteractions(nameRules);
        verify(users, never()).save(any());
        assertThat(registration.getStatus()).isEqualTo(PendingRegistrationStatus.USED);
    }

    /**
     * Proves a refused name writes nothing, so the token stays usable.
     * <p>
     * Cases: NameRules refuses → exception passes through; no save; registration still ACTIVE (spec FR-007).
     */
    @Test
    void refusedNameKeepsTheToken() {
        // Given: a usable registration and names that are refused
        PendingRegistration registration = active();
        when(registrations.findEmailByTokenHash(hash)).thenReturn(Optional.of(EMAIL));
        when(registrations.findByTokenHash(hash)).thenReturn(Optional.of(registration));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(nameRules.check("", "Nguyen")).thenThrow(new NameRejectedException(Map.of()));

        // When / Then: the refusal passes through and nothing changes
        assertThatThrownBy(() -> service.complete(TOKEN, "", "Nguyen")).isInstanceOf(NameRejectedException.class);
        verify(users, never()).save(any());
        assertThat(registration.getStatus()).isEqualTo(PendingRegistrationStatus.ACTIVE);
    }

    /**
     * Proves unknown tokens and tokens that became unusable while waiting for the lock create nothing.
     * <p>
     * Cases: no row → refused before the lock; row USED by the time the lock is held → refused
     * (spec FR-010).
     */
    @Test
    void refusesUnknownAndRaceLostTokens() {
        // When / Then: an unknown token is refused without taking the lock
        when(registrations.findEmailByTokenHash(hash)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.complete(TOKEN, "Bo", "Nguyen"))
                .isInstanceOf(RegistrationExpiredException.class);
        verifyNoInteractions(emailLock);
        // When / Then: a token used by the other submit is refused after the lock
        PendingRegistration used = active();
        used.markUsed(clock.instant());
        when(registrations.findEmailByTokenHash(hash)).thenReturn(Optional.of(EMAIL));
        when(registrations.findByTokenHash(hash)).thenReturn(Optional.of(used));
        assertThatThrownBy(() -> service.complete(TOKEN, "Bo", "Nguyen"))
                .isInstanceOf(RegistrationExpiredException.class);
        verify(users, never()).save(any());
    }

    private PendingRegistration active() {
        Instant now = clock.instant();
        return PendingRegistration.active(EMAIL, hash, now, now.plus(Duration.ofMinutes(30)));
    }
}
