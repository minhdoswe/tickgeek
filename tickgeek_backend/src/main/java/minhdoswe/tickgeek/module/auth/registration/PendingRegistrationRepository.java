package minhdoswe.tickgeek.module.auth.registration;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, Long> {

    /** Stops the email's current registration token working, before a new one is inserted (research R8). */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE pending_registrations SET status = 'REPLACED'
            WHERE email = :email AND status = 'ACTIVE'
            """, nativeQuery = true)
    int replaceActive(String email);

    Optional<PendingRegistration> findByTokenHash(String tokenHash);

    @Query("SELECT r.email FROM PendingRegistration r WHERE r.tokenHash = :tokenHash")
    Optional<String> findEmailByTokenHash(String tokenHash);
}
