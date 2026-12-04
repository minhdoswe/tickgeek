package minhdoswe.tickgeek.module.auth.signin;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import minhdoswe.tickgeek.module.auth.dto.TokenPair;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.support.MutableClock;
import minhdoswe.tickgeek.support.TestProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TokenRefreshServiceTest {

    private static final String TOKEN = "r".repeat(43);
    private static final UUID USER = UUID.fromString("0193f0b2-0000-7000-8000-000000000001");
    private static final UUID CHAIN = UUID.fromString("0193f0b2-0000-7000-8000-0000000000aa");
    private static final TokenPair SIGNED_IN = new TokenPair(
            "access", Instant.EPOCH, "refresh", Instant.EPOCH);

    private final MutableClock clock = new MutableClock();
    private final TokenHasher hasher = new TokenHasher();
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final SignInIssuer signIns = mock(SignInIssuer.class);
    private final TokenRefreshService service =
            new TokenRefreshService(refreshTokens, signIns, hasher, TestProperties.tokens(), clock);

    /**
     * Proves a live token is replaced and a new one issued in its chain.
     * <p>
     * Cases: live → replaced_at = now, issueInChain(user, chain, now) (research R3 last row).
     */
    @Test
    void rotatesALiveToken() {
        // Given: a live token
        RefreshToken live = stored();
        when(signIns.issueInChain(USER, CHAIN, clock.instant())).thenReturn(SIGNED_IN);

        // When / Then: it is replaced and a new token issued in the chain
        assertThat(service.refresh(TOKEN)).isEqualTo(SIGNED_IN);
        assertThat(live.getReplacedAt()).isEqualTo(clock.instant());
    }

    /**
     * Proves a replaced token works again within the grace without being replaced twice.
     * <p>
     * Cases: replaced 10 s ago → issueInChain; replaced_at unchanged (research R3, R4).
     */
    @Test
    void acceptsAReplacedTokenWithinTheGrace() {
        // Given: a token replaced 10 s ago
        RefreshToken replaced = stored();
        Instant replacedAt = clock.instant();
        replaced.markReplaced(replacedAt);
        clock.advance(Duration.ofSeconds(10));
        when(signIns.issueInChain(USER, CHAIN, clock.instant())).thenReturn(SIGNED_IN);

        // When / Then: a sibling token is issued and the old row is left as it was
        assertThat(service.refresh(TOKEN)).isEqualTo(SIGNED_IN);
        assertThat(replaced.getReplacedAt()).isEqualTo(replacedAt);
        verify(refreshTokens, never()).revokeChain(any(), any());
    }

    /**
     * Proves reuse after the grace is treated as theft: the chain is revoked and the call refused.
     * <p>
     * Cases: replaced 31 s ago → revokeChain(chain, now), RefreshRejectedException (spec FR-012a).
     */
    @Test
    void revokesTheChainOnReuseAfterTheGrace() {
        // Given: a token replaced 31 s ago
        stored().markReplaced(clock.instant());
        clock.advance(Duration.ofSeconds(31));

        // When / Then: the call is refused and the chain revoked
        assertThatThrownBy(() -> service.refresh(TOKEN)).isInstanceOf(RefreshRejectedException.class);
        verify(refreshTokens).revokeChain(CHAIN, clock.instant());
        verify(signIns, never()).issueInChain(any(), any(), any());
    }

    /**
     * Proves unknown, revoked and expired tokens are refused without issuing anything.
     * <p>
     * Cases: no row; revoked row; row 7 days old → RefreshRejectedException (research R3).
     */
    @Test
    void refusesUnknownRevokedAndExpiredTokens() {
        // When / Then: an unknown token is refused
        when(refreshTokens.findLockedByTokenHash(hasher.hash(TOKEN))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.refresh(TOKEN)).isInstanceOf(RefreshRejectedException.class);
        // When / Then: a revoked token is refused
        RefreshToken revoked = stored();
        ReflectionTestUtils.setField(revoked, "revokedAt", clock.instant());
        assertThatThrownBy(() -> service.refresh(TOKEN)).isInstanceOf(RefreshRejectedException.class);
        // When / Then: an expired token is refused
        stored();
        clock.advance(Duration.ofDays(7));
        assertThatThrownBy(() -> service.refresh(TOKEN)).isInstanceOf(RefreshRejectedException.class);
        verify(signIns, never()).issueInChain(any(), any(), any());
    }

    private RefreshToken stored() {
        Instant now = clock.instant();
        RefreshToken token = RefreshToken.issued(USER, CHAIN, hasher.hash(TOKEN), now, now.plus(Duration.ofDays(7)));
        when(refreshTokens.findLockedByTokenHash(hasher.hash(TOKEN))).thenReturn(Optional.of(token));
        return token;
    }
}
