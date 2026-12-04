package minhdoswe.tickgeek.integration;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/auth/registrations (specs/004-complete-registration/research.md R8–R10). */
class RegistrationEndpointIT extends AbstractSessionIT {

    private static final String BO = "bo@example.com";
    private static final String CHOOSE_FIRST = "Choose a different first name.";

    /**
     * Proves a valid name creates the account, uses up the token and signs the user in.
     * <p>
     * Cases: "  Bo  " / " Nguyen " → 200 SIGNED_IN with both tokens; users has Bo, Nguyen; the
     * registration USED with used_at; one refresh row (spec FR-009, US3 scenarios 1 and 3).
     */
    @Test
    void createsTheAccountAndSignsIn() throws Exception {
        // Given: a registration token
        String token = registrationToken(BO);

        // When: names with extra spaces are submitted
        register(token, "  Bo  ", " Nguyen ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("SIGNED_IN"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());

        // Then: one account with the cleaned names, the token used, one sign-in
        assertThat(jdbc.queryForList("SELECT first_name, last_name FROM users WHERE email = ?", BO))
                .containsExactly(Map.of("first_name", "Bo", "last_name", "Nguyen"));
        assertThat(registrationStatus(BO)).isEqualTo("USED");
        assertThat(count("SELECT count(*) FROM pending_registrations WHERE used_at IS NOT NULL")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM refresh_tokens")).isEqualTo(1);
    }

    /**
     * Proves runs of spaces inside a name are stored as one space.
     * <p>
     * Cases: "Mary   Ann" → stored "Mary Ann" (spec FR-004).
     */
    @Test
    void shrinksInnerSpaces() throws Exception {
        // Given / When: a name with a run of spaces is submitted
        register(registrationToken(BO), "Mary   Ann", "Nguyen").andExpect(status().isOk());

        // Then: it is stored with one space
        assertThat(jdbc.queryForObject("SELECT first_name FROM users WHERE email = ?", String.class, BO))
                .isEqualTo("Mary Ann");
    }

    /**
     * Proves a token creates at most one account and stops working after.
     * <p>
     * Cases: used token again → 400 REGISTRATION_EXPIRED, still one account (spec FR-010).
     */
    @Test
    void refusesAUsedToken() throws Exception {
        // Given: an account created with a token
        String token = registrationToken(BO);
        register(token, "Bo", "Nguyen").andExpect(status().isOk());

        // When / Then: the same token is refused
        expectExpired(register(token, "Bo", "Nguyen"));
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(1);
    }

    /**
     * Proves replaced, expired and unknown tokens create nothing.
     * <p>
     * Cases: token replaced by a newer code; token past its 30 minutes; unknown token → 400
     * REGISTRATION_EXPIRED, no account (spec FR-010, US2 scenario 3).
     */
    @Test
    void refusesTokensThatCanNoLongerBeUsed() throws Exception {
        // Given: a token replaced by a newer one
        String replaced = registrationToken(BO);
        clock.advance(PAST_COOLDOWN);
        String newer = registrationToken(BO);

        // When / Then: the replaced token is refused
        expectExpired(register(replaced, "Bo", "Nguyen"));
        // When / Then: the newer token is refused once it expires
        clock.advance(Duration.ofMinutes(31));
        expectExpired(register(newer, "Bo", "Nguyen"));
        // When / Then: an unknown token is refused
        expectExpired(register("x".repeat(43), "Bo", "Nguyen"));
        assertThat(count("SELECT count(*) FROM users")).isZero();
    }

    /**
     * Proves that if the email got an account meanwhile, the user is signed into it and the typed
     * name is ignored, even an empty one.
     * <p>
     * Cases: account inserted after the code check → 200 SIGNED_IN; names unchanged; one account;
     * the token USED (spec FR-010a).
     */
    @Test
    void signsIntoAnAccountThatAppearedMeanwhile() throws Exception {
        // Given: a token, then an account for the same email
        String token = registrationToken(BO);
        insertUser(BO);

        // When / Then: the submit signs into the existing account
        register(token, "", "").andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("SIGNED_IN"));
        assertThat(jdbc.queryForObject("SELECT first_name FROM users WHERE email = ?", String.class, BO))
                .isEqualTo("Ana");
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(1);
        assertThat(registrationStatus(BO)).isEqualTo("USED");
    }

    /**
     * Proves blocked words are refused by whole word and letter case, and accents count.
     * <p>
     * Cases: with "admin" blocked: "ADMIN", "Admin Bo", "Bo-Admin" → 400 VALIDATION_FAILED with
     * fields.firstName; "Badminton" and "Ádmin" → 200 (spec FR-005, US4 scenarios 4 and 5).
     */
    @Test
    void refusesBlockedWordsOnly() throws Exception {
        // Given: "admin" is blocked and a registration token
        block("admin");
        String token = registrationToken(BO);

        // When / Then: names containing the word are refused
        for (String name : new String[] {"ADMIN", "Admin Bo", "Bo-Admin"}) {
            register(token, name, "Nguyen")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.fields.firstName[0]").value(CHOOSE_FIRST));
        }
        // When / Then: the word inside a longer word, or with an accent, is accepted
        register(token, "Badminton", "Nguyen").andExpect(status().isOk());
        clock.advance(PAST_COOLDOWN);
        jdbc.update("DELETE FROM users");
        register(registrationToken(BO), "Ádmin", "Nguyen").andExpect(status().isOk());
    }

    /**
     * Proves a refused name leaves the token usable, and a word blocked meanwhile applies at once.
     * <p>
     * Cases: empty first name → 400 with fields.firstName, token still ACTIVE; "zork" blocked
     * after that → "Zork" refused; "Bo" → 200 (spec FR-006, FR-007, SC-005).
     */
    @Test
    void keepsTheTokenAfterARefusal() throws Exception {
        // Given: a registration token
        String token = registrationToken(BO);

        // When / Then: an empty first name is refused and the token stays usable
        register(token, " ", "Nguyen")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.firstName[0]").value("Enter your first name."));
        assertThat(registrationStatus(BO)).isEqualTo("ACTIVE");
        // When / Then: a word blocked now is refused on the next submit
        block("zork");
        register(token, "Zork", "Nguyen").andExpect(jsonPath("$.fields.firstName[0]").value(CHOOSE_FIRST));
        // When / Then: a valid name still works with the same token
        register(token, "Bo", "Nguyen").andExpect(status().isOk());
    }

    /**
     * Proves a request without a token gets a field message.
     * <p>
     * Cases: blank registrationToken → 400 VALIDATION_FAILED with fields.registrationToken.
     */
    @Test
    void requiresAToken() throws Exception {
        // When / Then: a blank token is refused as a validation error
        register("", "Bo", "Nguyen")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.registrationToken").exists());
    }

    private static void expectExpired(ResultActions result) throws Exception {
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("REGISTRATION_EXPIRED"));
    }
}
