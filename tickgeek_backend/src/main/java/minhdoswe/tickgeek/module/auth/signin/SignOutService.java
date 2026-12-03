package minhdoswe.tickgeek.module.auth.signin;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import minhdoswe.tickgeek.module.auth.token.TokenHasher;

/**
 * Signs one device out by revoking every token of its chain. Unknown tokens are ignored, so a
 * retry is harmless (specs/004-complete-registration/research.md R12).
 */
@Service
public class SignOutService {

    private final RefreshTokenRepository refreshTokens;
    private final TokenHasher hasher;
    private final Clock clock;

    public SignOutService(RefreshTokenRepository refreshTokens, TokenHasher hasher, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.hasher = hasher;
        this.clock = clock;
    }

    @Transactional
    public void signOut(String token) {
        refreshTokens.findByTokenHash(hasher.hash(token))
                .ifPresent(found -> refreshTokens.revokeChain(found.getChainId(), clock.instant()));
    }
}
