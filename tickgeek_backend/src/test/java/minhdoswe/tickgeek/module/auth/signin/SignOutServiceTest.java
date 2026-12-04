package minhdoswe.tickgeek.module.auth.signin;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.support.MutableClock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SignOutServiceTest {

    private static final String TOKEN = "r".repeat(43);
    private static final UUID CHAIN = UUID.fromString("0193f0b2-0000-7000-8000-0000000000aa");

    private final MutableClock clock = new MutableClock();
    private final TokenHasher hasher = new TokenHasher();
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final SignOutService service = new SignOutService(refreshTokens, hasher, clock);

    /**
     * Proves sign-out revokes the whole chain of the presented token.
     * <p>
     * Cases: known token → revokeChain(its chain, now) (specs/004-complete-registration/research.md R12).
     */
    @Test
    void revokesTheTokensChain() {
        // Given: a known token
        Instant now = clock.instant();
        UUID user = UUID.fromString("0193f0b2-0000-7000-8000-000000000001");
        when(refreshTokens.findByTokenHash(hasher.hash(TOKEN))).thenReturn(Optional.of(
                RefreshToken.issued(user, CHAIN, hasher.hash(TOKEN), now, now.plus(Duration.ofDays(7)))));

        // When: the device signs out
        service.signOut(TOKEN);

        // Then: its chain is revoked
        verify(refreshTokens).revokeChain(CHAIN, now);
    }

    /**
     * Proves an unknown token is ignored, so signing out twice is harmless.
     * <p>
     * Cases: unknown token → nothing revoked, no exception.
     */
    @Test
    void ignoresUnknownTokens() {
        // Given: an unknown token
        when(refreshTokens.findByTokenHash(hasher.hash(TOKEN))).thenReturn(Optional.empty());

        // When: it is used to sign out
        service.signOut(TOKEN);

        // Then: nothing is revoked
        verify(refreshTokens, never()).revokeChain(any(), any());
    }
}
