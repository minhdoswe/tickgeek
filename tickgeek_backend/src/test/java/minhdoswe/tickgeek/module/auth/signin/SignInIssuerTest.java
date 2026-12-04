package minhdoswe.tickgeek.module.auth.signin;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;

import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.dto.TokenPair;
import minhdoswe.tickgeek.module.auth.token.AccessTokenIssuer;
import minhdoswe.tickgeek.module.auth.token.OpaqueTokenGenerator;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.module.auth.user.User;
import minhdoswe.tickgeek.support.TestProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SignInIssuerTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    private static final UUID USER_ID = UUID.fromString("0193f0b2-0000-7000-8000-000000000001");
    private static final String REFRESH = "r".repeat(43);

    private final AccessTokenIssuer accessTokens = mock(AccessTokenIssuer.class);
    private final OpaqueTokenGenerator generator = mock(OpaqueTokenGenerator.class);
    private final TokenHasher hasher = new TokenHasher();
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final SignInIssuer issuer =
            new SignInIssuer(accessTokens, generator, hasher, refreshTokens, TestProperties.tokens());

    /**
     * Proves a sign-in returns both tokens and stores only the refresh token's hash, so a database
     * leak gives no working refresh token.
     * <p>
     * Cases: access JWT from AccessTokenIssuer(user id, now); one refresh row with the user id,
     * SHA-256 of the token, created now, expiring now + 7 d; the raw token and both expiry times
     * returned (specs/003-validate-code/research.md R7, R9; spec FR-008b).
     */
    @Test
    void returnsBothTokensAndStoresOnlyTheRefreshHash() {
        // Given: an account and the token sources
        User user = mock(User.class);
        when(user.getId()).thenReturn(USER_ID);
        Jwt jwt = Jwt.withTokenValue("access-jwt").header("alg", "HS256").subject(USER_ID.toString())
                .issuedAt(NOW).expiresAt(NOW.plus(Duration.ofMinutes(10))).build();
        when(accessTokens.issue(USER_ID, NOW)).thenReturn(jwt);
        when(generator.next()).thenReturn(REFRESH);

        // When: the account is signed in
        CodeVerificationResponse.SignedIn signedIn = issuer.issue(user, NOW);

        // Then: both tokens and their expiry times are returned
        assertThat(signedIn).isEqualTo(new CodeVerificationResponse.SignedIn(
                "access-jwt", NOW.plus(Duration.ofMinutes(10)), REFRESH, NOW.plus(Duration.ofDays(7))));
        // Then: one refresh row holds the hash, never the token
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getValue().getTokenHash()).isEqualTo(hasher.hash(REFRESH)).isNotEqualTo(REFRESH);
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
        assertThat(saved.getValue().getRevokedAt()).isNull();
        assertThat(saved.getValue().getChainId()).isNotNull();
    }

    /**
     * Proves each sign-in starts its own chain, so signing out on one device leaves the others
     * signed in.
     * <p>
     * Cases: two sign-ins of the same account → two different chain ids
     * (specs/004-complete-registration/research.md R2; spec FR-013).
     */
    @Test
    void eachSignInStartsANewChain() {
        // Given: an account and the token sources
        User user = mock(User.class);
        when(user.getId()).thenReturn(USER_ID);
        stubTokens();

        // When: the account signs in twice
        issuer.issue(user, NOW);
        issuer.issue(user, NOW);

        // Then: the two refresh rows belong to different chains
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens, times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(0).getChainId())
                .isNotEqualTo(saved.getAllValues().get(1).getChainId());
    }

    /**
     * Proves a renewal stays in the device's chain and gets a full refresh lifetime from the
     * renewal, so an active user is never signed out.
     * <p>
     * Cases: issueInChain(user, chain, later) → the row has that chain and expires at later + 7 d
     * (specs/004-complete-registration/research.md R2; spec SC-007).
     */
    @Test
    void renewalKeepsTheChainAndSlidesTheExpiry() {
        // Given: an existing chain and a renewal one day after sign-in
        UUID chain = UUID.fromString("0193f0b2-0000-7000-8000-0000000000aa");
        Instant later = NOW.plus(Duration.ofDays(1));
        stubTokens();

        // When: tokens are issued in that chain
        TokenPair signedIn = issuer.issueInChain(USER_ID, chain, later);

        // Then: the new row is in the same chain and lives 7 days from the renewal
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(saved.capture());
        assertThat(saved.getValue().getChainId()).isEqualTo(chain);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(later.plus(Duration.ofDays(7)));
        assertThat(signedIn.refreshTokenExpiresAt()).isEqualTo(later.plus(Duration.ofDays(7)));
    }

    private void stubTokens() {
        Jwt jwt = Jwt.withTokenValue("access-jwt").header("alg", "HS256").subject(USER_ID.toString())
                .issuedAt(NOW).expiresAt(NOW.plus(Duration.ofMinutes(10))).build();
        when(accessTokens.issue(eq(USER_ID), any())).thenReturn(jwt);
        when(generator.next()).thenReturn(REFRESH);
    }
}
