package minhdoswe.tickgeek.module.auth.registration;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.token.OpaqueTokenGenerator;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.support.TestProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RegistrationStarterTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    private static final String EMAIL = "bo@example.com";
    private static final String TOKEN = "t".repeat(43);

    private final PendingRegistrationRepository registrations = mock(PendingRegistrationRepository.class);
    private final OpaqueTokenGenerator generator = mock(OpaqueTokenGenerator.class);
    private final TokenHasher hasher = new TokenHasher();
    private final RegistrationStarter starter =
            new RegistrationStarter(registrations, generator, hasher, TestProperties.tokens());

    /**
     * Proves a new registration first retires the email's earlier one, then stores only the new
     * token's hash, so at most one registration token works and a database leak gives none.
     * <p>
     * Cases: replaceActive(email) before save; the saved row is ACTIVE with SHA-256 of the token,
     * created now, expiring now + 30 min; the email, raw token and expiry returned
     * (specs/003-validate-code/research.md R7, R8; spec FR-010, FR-011).
     */
    @Test
    void replacesTheEarlierRegistrationAndStoresOnlyTheHash() {
        // Given: a fresh token
        when(generator.next()).thenReturn(TOKEN);

        // When: a registration is started
        CodeVerificationResponse.RegistrationRequired started = starter.start(EMAIL, NOW);

        // Then: the email, token and expiry are returned
        assertThat(started).isEqualTo(
                new CodeVerificationResponse.RegistrationRequired(EMAIL, TOKEN, NOW.plus(Duration.ofMinutes(30))));
        // Then: the earlier registration was replaced before the new row was saved
        ArgumentCaptor<PendingRegistration> saved = ArgumentCaptor.forClass(PendingRegistration.class);
        InOrder order = inOrder(registrations);
        order.verify(registrations).replaceActive(EMAIL);
        order.verify(registrations).save(saved.capture());
        // Then: the new row is ACTIVE and holds the hash, never the token
        assertThat(saved.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(saved.getValue().getStatus()).isEqualTo(PendingRegistrationStatus.ACTIVE);
        assertThat(saved.getValue().getTokenHash()).isEqualTo(hasher.hash(TOKEN)).isNotEqualTo(TOKEN);
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        assertThat(saved.getValue().getUsedAt()).isNull();
    }
}
