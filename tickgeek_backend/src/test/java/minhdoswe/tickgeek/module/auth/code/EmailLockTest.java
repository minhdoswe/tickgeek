package minhdoswe.tickgeek.module.auth.code;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EmailLockTest {

    private final CodeLockRepository repository = mock(CodeLockRepository.class);
    private final EmailLock lock = new EmailLock(repository);

    /**
     * Proves a free lock is simply taken, so requests for an email that nobody else is using run
     * normally.
     * <p>
     * Cases: lockOrRefuse → acquire called once with the email.
     */
    @Test
    void takesTheLock() {
        // When: the lock is requested
        lock.lockOrRefuse("ana@x.com");

        // Then: the repository took it
        verify(repository).acquire("ana@x.com");
    }

    /**
     * Proves a lock that can't be taken in time is refused like a limit, with the generic message,
     * so a stuck request for one email turns its retries into quick 429s instead of server errors,
     * and the response reveals nothing about other requests.
     * <p>
     * Cases: the lock wait ends with lock_timeout → generic TooManyRequestsException, no
     * Retry-After (specs/001-request-code/research.md R5; specs/003-validate-code/research.md R2).
     */
    @Test
    void lockTimeoutIsRefusedWithTheGenericMessage() {
        // Given: another request for the email holds the lock past lock_timeout
        doThrow(new CannotAcquireLockException("canceling statement due to lock timeout"))
                .when(repository).acquire("ana@x.com");

        // When / Then: the request is refused with the generic message and no wait time
        assertThatThrownBy(() -> lock.lockOrRefuse("ana@x.com"))
                .isInstanceOfSatisfying(TooManyRequestsException.class, exception -> {
                    assertThat(exception.getMessage()).isEqualTo(TooManyRequestsException.GENERIC_MESSAGE);
                    assertThat(exception.retryAfterSeconds()).isEmpty();
                });
    }
}
