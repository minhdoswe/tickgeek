package minhdoswe.tickgeek.module.auth.signin;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import minhdoswe.tickgeek.config.TokenProperties;
import minhdoswe.tickgeek.module.auth.dto.TokenPair;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;

/**
    (specs/004-complete-registration/research.md R2–R4).
 */
@Service
public class TokenRefreshService {

    private final RefreshTokenRepository refreshTokens;
    private final SignInIssuer signIns;
    private final TokenHasher hasher;
    private final TokenProperties properties;
    private final Clock clock;

    public TokenRefreshService(RefreshTokenRepository refreshTokens, SignInIssuer signIns, TokenHasher hasher,
            TokenProperties properties, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.signIns = signIns;
        this.hasher = hasher;
        this.properties = properties;
        this.clock = clock;
    }

    /** refresh
     *      - find the current refresh token ( lock the row ( SELECT FOR UPDATE))
     *      - revoked -> throw exception
     *      - replaced -> 
     *          + in grace ?  generate sibling token : revoke all the token on that device + throw exception
     *      - expired : throw exception
     *      - mark replaced
     *      - generate new token pair           
     */
    @Transactional(noRollbackFor = RefreshRejectedException.class)
    public TokenPair refresh(String token) {
        Instant now = clock.instant();
        RefreshToken current = refreshTokens.findLockedByTokenHash(hasher.hash(token))
                .orElseThrow(RefreshRejectedException::new);
        if (current.getRevokedAt() != null) {
            throw new RefreshRejectedException();
        }
        if (current.getReplacedAt() != null) {
            return reuseOfReplaced(current, now);
        }
        if (current.isExpiredAt(now)) {
            throw new RefreshRejectedException();
        }
        current.markReplaced(now);
        return signIns.issueInChain(current.getUserId(), current.getChainId(), now);
    }

    /** Within the grace: 
     *      generate sibling token. 
     *  After it: 
     *      the token was probably stolen -> revoke every token have the same chain */
    private TokenPair reuseOfReplaced(RefreshToken replaced, Instant now) {
        if (replaced.isReplacedWithin(properties.refreshReuseGrace(), now)) {
            return signIns.issueInChain(replaced.getUserId(), replaced.getChainId(), now);
        }
        refreshTokens.revokeChain(replaced.getChainId(), now);
        throw new RefreshRejectedException();
    }
}
