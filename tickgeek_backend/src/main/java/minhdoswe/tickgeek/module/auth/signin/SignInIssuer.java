package minhdoswe.tickgeek.module.auth.signin;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import minhdoswe.tickgeek.config.TokenProperties;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.dto.TokenPair;
import minhdoswe.tickgeek.module.auth.token.AccessTokenIssuer;
import minhdoswe.tickgeek.module.auth.token.OpaqueTokenGenerator;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.module.auth.user.User;

/**
 * Issues an access JWT plus a new refresh token row. A sign-in starts a new chain; a renewal stays
 * in its chain. Other chains of the account stay valid (specs/003-validate-code/research.md R9,
 * specs/004-complete-registration/research.md R2).
 */
@Component
public class SignInIssuer {

    private final AccessTokenIssuer accessTokens;
    private final OpaqueTokenGenerator generator;
    private final TokenHasher hasher;
    private final RefreshTokenRepository refreshTokens;
    private final TokenProperties properties;

    public SignInIssuer(AccessTokenIssuer accessTokens, OpaqueTokenGenerator generator, TokenHasher hasher,
            RefreshTokenRepository refreshTokens, TokenProperties properties) {
        this.accessTokens = accessTokens;
        this.generator = generator;
        this.hasher = hasher;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
    }

    /** Signs an account in on a new device: a new chain. */
    @Transactional(propagation = Propagation.MANDATORY)
    public CodeVerificationResponse.SignedIn issue(User user, Instant now) {
        return CodeVerificationResponse.SignedIn.from(issueInChain(user.getId(), UUID.randomUUID(), now));
    }

    /** Issues tokens in an existing chain; the refresh token is valid for refresh-ttl from now. */
    @Transactional(propagation = Propagation.MANDATORY)
    public TokenPair issueInChain(UUID userId, UUID chainId, Instant now) {
        Jwt access = accessTokens.issue(userId, now);
        String refresh = generator.next();
        Instant refreshExpiresAt = now.plus(properties.refreshTtl());
        refreshTokens.save(RefreshToken.issued(userId, chainId, hasher.hash(refresh), now, refreshExpiresAt));
        return new TokenPair(
                access.getTokenValue(), access.getExpiresAt(), refresh, refreshExpiresAt);
    }
}
