package minhdoswe.tickgeek.module.auth.registration;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Permission for one verified email to create an account. Only the token's SHA-256 is stored
 * (specs/003-validate-code/data-model.md).
 */
@Entity
@Table(name = "pending_registrations")
public class PendingRegistration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PendingRegistrationStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    protected PendingRegistration() {
    }

    public static PendingRegistration active(String email, String tokenHash, Instant now, Instant expiresAt) {
        PendingRegistration registration = new PendingRegistration();
        registration.email = email;
        registration.tokenHash = tokenHash;
        registration.status = PendingRegistrationStatus.ACTIVE;
        registration.createdAt = now;
        registration.expiresAt = expiresAt;
        return registration;
    }

    /** A registration token works while its row is ACTIVE and not expired. */
    public boolean isUsableAt(Instant now) {
        return status == PendingRegistrationStatus.ACTIVE && expiresAt.isAfter(now);
    }

    public void markUsed(Instant now) {
        status = PendingRegistrationStatus.USED;
        usedAt = now;
    }

    public String getEmail() {
        return email;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public PendingRegistrationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }
}
