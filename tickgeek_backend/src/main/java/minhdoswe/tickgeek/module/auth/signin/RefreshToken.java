package minhdoswe.tickgeek.module.auth.signin;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One refresh token. Only its SHA-256 is stored. All tokens from one sign-in on one device share a
 * chain (specs/004-complete-registration/data-model.md).
 */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "chain_id", nullable = false)
    private UUID chainId;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Set when rotation replaces this token with a new one in the same chain. */
    @Column(name = "replaced_at")
    private Instant replacedAt;

    /** Set by sign-out or by the theft alarm, for every token of the chain. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected RefreshToken() {
    }

    public static RefreshToken issued(UUID userId, UUID chainId, String tokenHash, Instant now, Instant expiresAt) {
        RefreshToken token = new RefreshToken();
        token.userId = userId;
        token.chainId = chainId;
        token.tokenHash = tokenHash;
        token.createdAt = now;
        token.expiresAt = expiresAt;
        return token;
    }

    public void markReplaced(Instant now) {
        replacedAt = now;
    }

    /** True while a replaced token may still be used, so two tabs renewing at once both succeed. */
    public boolean isReplacedWithin(Duration grace, Instant now) {
        return replacedAt != null && now.isBefore(replacedAt.plus(grace));
    }

    public boolean isExpiredAt(Instant now) {
        return !expiresAt.isAfter(now);
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getChainId() {
        return chainId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getReplacedAt() {
        return replacedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
