package minhdoswe.tickgeek.module.auth.signin;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** SELECT … FOR UPDATE (specs/004-complete-registration/research.md R3). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findLockedByTokenHash(String tokenHash);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Ends a device's sign-in: sign-out and the theft alarm (research R4, R12). */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE RefreshToken t SET t.revokedAt = :now WHERE t.chainId = :chainId AND t.revokedAt IS NULL")
    int revokeChain(UUID chainId, Instant now);
}
