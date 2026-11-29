package minhdoswe.tickgeek.module.auth.code;

import org.springframework.dao.CannotAcquireLockException;
import org.springframework.stereotype.Component;

/**
 * Takes the per-email lock shared by code requests and code checks. A lock that can't be taken in
 * time is refused with the generic 429 (specs/001-request-code/research.md R5,
 * specs/003-validate-code/research.md R2).
 */
@Component
public class EmailLock {

    private final CodeLockRepository lock;

    public EmailLock(CodeLockRepository lock) {
        this.lock = lock;
    }

    public void lockOrRefuse(String email) {
        try {
            lock.acquire(email);
        } catch (CannotAcquireLockException timedOut) {
            throw TooManyRequestsException.generic();
        }
    }
}
