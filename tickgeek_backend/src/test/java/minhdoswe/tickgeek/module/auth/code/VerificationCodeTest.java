package minhdoswe.tickgeek.module.auth.code;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import minhdoswe.tickgeek.module.auth.limit.CodeRequestContext;

import static org.assertj.core.api.Assertions.assertThat;

class VerificationCodeTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    /**
     * Proves a code counts as expired from its expiry instant on, and a code without an expiry
     * (still PENDING) never does.
     * <p>
     * Cases: no expiry → false; now before expiry → false; now = expiry → true; after → true
     * (specs/003-validate-code/research.md R3: expires_at <= now).
     */
    @Test
    void expiresFromItsExpiryInstantOn() {
        // Given: a code with no expiry yet
        VerificationCode code = code();
        assertThat(code.isExpiredAt(NOW)).isFalse();

        // When: it gets an expiry
        ReflectionTestUtils.setField(code, "expiresAt", NOW);

        // Then: it is live before it, and expired at and after it
        assertThat(code.isExpiredAt(NOW.minusSeconds(1))).isFalse();
        assertThat(code.isExpiredAt(NOW)).isTrue();
        assertThat(code.isExpiredAt(NOW.plusSeconds(1))).isTrue();
    }

    /**
     * Proves wrong tries are counted and the try that reaches the limit invalidates the code.
     * <p>
     * Cases: limit 2 → 1st try false, count 1, status unchanged; 2nd try true, count 2, INVALIDATED.
     */
    @Test
    void invalidatesWhenTheLimitIsReached() {
        // Given: a live code
        VerificationCode code = code();

        // When / Then: the first wrong try only counts
        assertThat(code.recordWrongTry(2)).isFalse();
        assertThat(code.getAttemptCount()).isEqualTo(1);
        assertThat(code.getStatus()).isEqualTo(CodeStatus.PENDING);
        // When / Then: the try that reaches the limit invalidates it
        assertThat(code.recordWrongTry(2)).isTrue();
        assertThat(code.getAttemptCount()).isEqualTo(2);
        assertThat(code.getStatus()).isEqualTo(CodeStatus.INVALIDATED);
    }

    /**
     * Proves a used code records when it was used.
     * <p>
     * Cases: markUsed(now) → USED, used_at = now.
     */
    @Test
    void marksItselfUsed() {
        // When: the code is used
        VerificationCode code = code();
        code.markUsed(NOW);

        // Then: it is USED at that time
        assertThat(code.getStatus()).isEqualTo(CodeStatus.USED);
        assertThat(code.getUsedAt()).isEqualTo(NOW);
    }

    private static VerificationCode code() {
        return VerificationCode.pending(new CodeRequestContext("ana@x.com", "1.2.3.4", NOW), "hmac",
                UUID.fromString("019a7a2c-0000-7000-8000-000000000009"));
    }
}
