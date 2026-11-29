package minhdoswe.tickgeek.module.auth.signin;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;

import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.token.AccessTokenIssuer;
import minhdoswe.tickgeek.module.auth.token.OpaqueTokenGenerator;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.module.auth.user.User;
import minhdoswe.tickgeek.support.TestProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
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
    }
}
