package minhdoswe.tickgeek.integration;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/auth/registration-lookups (specs/004-complete-registration/research.md R7). */
class RegistrationLookupEndpointIT extends AbstractSessionIT {

    private static final String BO = "bo@example.com";
    private static final String EXPIRED = "Your sign-up has expired. Sign in again.";

    /**
     * Proves the name page can show which email the sign-up is for.
     * <p>
     * Cases: active token → 200 with the normalized email and the expiry (spec FR-003).
     */
    @Test
    void returnsTheEmailOfAnActiveToken() throws Exception {
        // Given: a registration token for a new email
        String token = registrationToken(BO);

        // When / Then: its email and expiry are returned
        lookup(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(BO))
                .andExpect(jsonPath("$.registrationExpiresAt").value(
                        clock.instant().plus(Duration.ofMinutes(30)).toString()));
    }

    /**
     * Proves the name page won't open for a token that can't create an account any more.
     * <p>
     * Cases: replaced by a newer code, expired, used, unknown → 400 REGISTRATION_EXPIRED
     * (spec FR-003, FR-010).
     */
    @Test
    void refusesTokensThatCanNoLongerBeUsed() throws Exception {
        // Given: a token replaced by a newer code for the same email
        String replaced = registrationToken(BO);
        clock.advance(PAST_COOLDOWN);
        String newer = registrationToken(BO);
        expectExpired(replaced);

        // Given / When / Then: a used token is refused
        jdbc.update("UPDATE pending_registrations SET status = 'USED' WHERE status = 'ACTIVE'");
        expectExpired(newer);

        // Given / When / Then: an expired token is refused
        jdbc.update("UPDATE pending_registrations SET status = 'ACTIVE' WHERE status = 'USED'");
        clock.advance(Duration.ofMinutes(31));
        expectExpired(newer);

        // When / Then: an unknown token is refused
        expectExpired("x".repeat(43));
    }

    /**
     * Proves a request without a token gets a field message, not a server error.
     * <p>
     * Cases: blank registrationToken → 400 VALIDATION_FAILED with fields.registrationToken.
     */
    @Test
    void requiresAToken() throws Exception {
        // When / Then: a blank token is refused as a validation error
        lookup("")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.registrationToken").exists());
    }

    private void expectExpired(String token) throws Exception {
        lookup(token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("REGISTRATION_EXPIRED"))
                .andExpect(jsonPath("$.message").value(EXPIRED));
    }
}
