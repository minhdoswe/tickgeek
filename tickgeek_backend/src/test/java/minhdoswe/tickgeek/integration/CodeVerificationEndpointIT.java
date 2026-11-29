package minhdoswe.tickgeek.integration;

import java.sql.Timestamp;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import minhdoswe.tickgeek.module.auth.code.CodeRejectedException;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationBody;
import minhdoswe.tickgeek.module.auth.dto.EmailRules;
import minhdoswe.tickgeek.module.auth.token.TokenHasher;
import minhdoswe.tickgeek.support.MutableClock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasLength;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/auth/code-verifications end to end (specs/003-validate-code/research.md R15). */
class CodeVerificationEndpointIT extends AbstractCodeVerificationIT {

    private static final String ANA = "ana@example.com";
    private static final String BO = "bo@example.com";
    private static final int TOKEN_LENGTH = 43;

    private final TokenHasher tokenHasher = new TokenHasher();

    /**
     * Proves a correct code signs a known account in and stores only a hash of the refresh token,
     * while the account itself is left alone.
     * <p>
     * Cases: account + live code → 200 SIGNED_IN, access token, access expiry now + 10 min, a
     * 43-character refresh token expiring now + 7 d; one refresh_tokens row holding SHA-256 of the
     * token; the code USED with used_at; the users row unchanged (spec US3, FR-008, FR-008b).
     */
    @Test
    void correctCodeSignsAKnownAccountIn() throws Exception {
        // Given: an account and a live code
        UUID userId = insertUser(ANA);
        Map<String, Object> userBefore = jdbc.queryForMap("SELECT * FROM users WHERE id = ?", userId);
        String code = liveCode(ANA);

        // When: the right code is checked
        ResultActions result = verify(ANA, code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("SIGNED_IN"))
                .andExpect(jsonPath("$.accessToken").value(not(emptyString())))
                .andExpect(jsonPath("$.accessTokenExpiresAt").value(at(Duration.ofMinutes(10))))
                .andExpect(jsonPath("$.refreshToken").value(hasLength(TOKEN_LENGTH)))
                .andExpect(jsonPath("$.refreshTokenExpiresAt").value(at(Duration.ofDays(7))));

        // Then: one refresh row for the account, holding the hash and not the token
        String refreshToken = JsonPath.read(body(result), "$.refreshToken");
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE user_id = ?", userId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT token_hash FROM refresh_tokens", String.class))
                .isEqualTo(tokenHasher.hash(refreshToken))
                .isNotEqualTo(refreshToken);
        // Then: the code is used up, and the account is unchanged
        assertThat(codeStatus(ANA)).isEqualTo("USED");
        assertThat(jdbc.queryForObject("SELECT used_at FROM verification_codes WHERE email = ?", Timestamp.class, ANA))
                .isNotNull();
        assertThat(jdbc.queryForMap("SELECT * FROM users WHERE id = ?", userId)).isEqualTo(userBefore);
    }

    /**
     * Proves each sign-in adds its own refresh token and leaves the others valid, so signing in on
     * a second device doesn't sign the first one out.
     * <p>
     * Cases: two sign-ins of one account → two refresh_tokens rows; the first row unchanged
     * (spec FR-008b; quickstart scenario 5).
     */
    @Test
    void eachSignInAddsItsOwnRefreshToken() throws Exception {
        // Given: an account signed in once
        insertUser(ANA);
        verify(ANA, liveCode(ANA)).andExpect(status().isOk());
        Map<String, Object> firstRow = jdbc.queryForMap("SELECT * FROM refresh_tokens");

        // When: the account signs in again with a new code
        clock.advance(PAST_COOLDOWN);
        verify(ANA, liveCode(ANA)).andExpect(status().isOk());

        // Then: two rows, and the first is untouched
        assertThat(count("SELECT count(*) FROM refresh_tokens")).isEqualTo(2);
        assertThat(jdbc.queryForMap("SELECT * FROM refresh_tokens WHERE id = ?", firstRow.get("id"))).isEqualTo(firstRow);
    }

    /**
     * Proves a code works only once.
     * <p>
     * Cases: a used code submitted again → 400 INVALID_CODE (spec US3 scenario 2, FR-007).
     */
    @Test
    void usedCodeIsRefused() throws Exception {
        // Given: a code that already signed the account in
        insertUser(ANA);
        String code = liveCode(ANA);
        verify(ANA, code).andExpect(status().isOk());

        // When / Then: the same code is refused
        verify(ANA, code)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(CodeRejectedException.INVALID_CODE));
    }

    /**
     * Proves a correct code for an email with no account grants a registration permit and creates
     * no account, storing only a hash of the token.
     * <p>
     * Cases: no account + live code → 200 REGISTRATION_REQUIRED with the email, a 43-character
     * token expiring now + 30 min; one ACTIVE pending registration holding SHA-256 of the token;
     * no users and no refresh_tokens rows (spec US4, FR-009, FR-011, SC-004).
     */
    @Test
    void correctCodeForUnknownEmailGrantsARegistration() throws Exception {
        // When: the right code is checked for an email with no account
        ResultActions result = verify(BO, liveCode(BO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REGISTRATION_REQUIRED"))
                .andExpect(jsonPath("$.email").value(BO))
                .andExpect(jsonPath("$.registrationToken").value(hasLength(TOKEN_LENGTH)))
                .andExpect(jsonPath("$.registrationExpiresAt").value(at(Duration.ofMinutes(30))));

        // Then: one ACTIVE registration holding the hash, and no account or sign-in
        String token = JsonPath.read(body(result), "$.registrationToken");
        assertThat(jdbc.queryForObject("SELECT token_hash FROM pending_registrations WHERE email = ? AND status = 'ACTIVE'",
                String.class, BO)).isEqualTo(tokenHasher.hash(token)).isNotEqualTo(token);
        assertThat(count("SELECT count(*) FROM pending_registrations")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM users")).isZero();
        assertThat(count("SELECT count(*) FROM refresh_tokens")).isZero();
    }

    /**
     * Proves a new registration makes the earlier one for that email stop working, so only the
     * latest token is valid.
     * <p>
     * Cases: two verified codes for one email → the first row REPLACED, the second ACTIVE, one
     * ACTIVE row in total (spec US4 scenario 2, FR-010).
     */
    @Test
    void newRegistrationReplacesTheEarlierOne() throws Exception {
        // Given: a registration for the email
        verify(BO, liveCode(BO)).andExpect(status().isOk());

        // When: the email verifies a new code
        clock.advance(PAST_COOLDOWN);
        verify(BO, liveCode(BO)).andExpect(status().isOk());

        // Then: the first is replaced and only the second is active
        assertThat(jdbc.queryForList("SELECT status FROM pending_registrations ORDER BY id", String.class))
                .containsExactly("REPLACED", "ACTIVE");
    }

    /**
     * Proves a wrong code is refused with a message that lets the user try again, and is counted.
     * <p>
     * Cases: wrong code → 400 INVALID_CODE "That code is incorrect or has expired.";
     * attempt_count 1 (spec US5 scenario 1).
     */
    @Test
    void wrongCodeIsRefusedAndCounted() throws Exception {
        // Given: a live code
        String code = liveCode(ANA);

        // When / Then: another code is refused
        verify(ANA, otherThan(code))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(CodeRejectedException.INVALID_CODE))
                .andExpect(jsonPath("$.message").value(CodeRejectedException.INVALID_CODE_MESSAGE));
        // Then: the try was counted
        assertThat(attemptCount(ANA)).isEqualTo(1);
    }

    /**
     * Proves the 5th wrong code uses the code up, so even the right code no longer works and the
     * user must request a new one.
     * <p>
     * Cases: wrong tries 1–4 → INVALID_CODE; the 5th → CODE_ATTEMPTS_EXCEEDED "Too many incorrect
     * tries. Request a new code.", code INVALIDATED; then the right code → INVALID_CODE
     * (spec US5 scenario 2, FR-006, SC-002).
     */
    @Test
    void fifthWrongCodeUsesTheCodeUp() throws Exception {
        // Given: a live code
        String code = liveCode(ANA);

        // When / Then: 4 wrong tries are refused as incorrect
        for (int tries = 1; tries <= 4; tries++) {
            verify(ANA, otherThan(code)).andExpect(jsonPath("$.error").value(CodeRejectedException.INVALID_CODE));
        }
        // When / Then: the 5th uses the code up
        verify(ANA, otherThan(code))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(CodeRejectedException.ATTEMPTS_EXCEEDED))
                .andExpect(jsonPath("$.message").value(CodeRejectedException.ATTEMPTS_EXCEEDED_MESSAGE));
        assertThat(codeStatus(ANA)).isEqualTo("INVALIDATED");
        assertThat(attemptCount(ANA)).isEqualTo(5);
        // When / Then: the right code no longer works
        verify(ANA, code).andExpect(jsonPath("$.error").value(CodeRejectedException.INVALID_CODE));
    }

    /**
     * Proves a code past its 10-minute lifetime is refused without being counted.
     * <p>
     * Cases: clock + 10 min, right code → INVALID_CODE; attempt_count 0 (spec US5 scenario 3).
     */
    @Test
    void expiredCodeIsRefused() throws Exception {
        // Given: a code whose lifetime has passed
        String code = liveCode(ANA);
        clock.advance(Duration.ofMinutes(10));

        // When / Then: the right code is refused, and nothing is counted
        verify(ANA, code).andExpect(jsonPath("$.error").value(CodeRejectedException.INVALID_CODE));
        assertThat(attemptCount(ANA)).isZero();
    }

    /**
     * Proves an older code stops working once a newer one is requested.
     * <p>
     * Cases: code A, then code B for the same email; A submitted → INVALID_CODE (spec US5
     * scenario 4).
     */
    @Test
    void replacedCodeIsRefused() throws Exception {
        // Given: code A, then a newer code B
        String first = liveCode(ANA);
        clock.advance(PAST_COOLDOWN);
        String second = liveCode(ANA);
        assertThat(second).as("the two random codes differ").isNotEqualTo(first);

        // When / Then: the older code is refused
        verify(ANA, first).andExpect(jsonPath("$.error").value(CodeRejectedException.INVALID_CODE));
    }

    /**
     * Proves a code whose email hasn't been accepted yet can't be used, and the try counts.
     * <p>
     * Cases: the provider keeps failing, code still PENDING → INVALID_CODE; attempt_count 1
     * (spec Edge Cases, 002 SC-003).
     */
    @Test
    void codeNotYetLiveIsRefusedAndCounted() throws Exception {
        // Given: a code whose email can't be sent
        emailSender.alwaysFail();
        requestCode(ANA).andExpect(status().isAccepted());

        // When / Then: any code is refused, and the try counts
        verify(ANA, "123456").andExpect(jsonPath("$.error").value(CodeRejectedException.INVALID_CODE));
        assertThat(codeStatus(ANA)).isEqualTo("PENDING");
        assertThat(attemptCount(ANA)).isEqualTo(1);
    }

    /**
     * Proves a refusal looks the same whether or not the email has an account, so it reveals
     * nothing about who is registered.
     * <p>
     * Cases: wrong code for a known and an unknown email → same status and body (spec SC-005).
     */
    @Test
    void refusalsLookTheSameForKnownAndUnknownEmails() throws Exception {
        // Given: one email with an account and one without, each with a live code
        insertUser(ANA);
        String anaCode = liveCode(ANA);
        String boCode = liveCode(BO);

        // When: each gets a wrong code
        ResultActions known = verify(ANA, otherThan(anaCode)).andExpect(status().isBadRequest());
        ResultActions unknown = verify(BO, otherThan(boCode)).andExpect(status().isBadRequest());

        // Then: the two answers are identical
        assertThat(body(known)).isEqualTo(body(unknown));
    }

    /**
     * Proves malformed input is refused with the field messages the screens show, before any code
     * is checked.
     * <p>
     * Cases: code "12345", "12a456" or missing → fields.code "Enter the full 6-digit code.";
     * empty or malformed email → fields.email with the 001 messages (contracts/auth-api.md).
     */
    @Test
    void malformedInputIsRefusedWithFieldMessages() throws Exception {
        // When / Then: a short, non-numeric or missing code is refused
        for (String body : new String[] {
                "{\"email\":\"ana@example.com\",\"code\":\"12345\"}",
                "{\"email\":\"ana@example.com\",\"code\":\"12a456\"}",
                "{\"email\":\"ana@example.com\"}"}) {
            postJson(VERIFY_PATH, body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.fields.code[0]").value(CodeVerificationBody.INCOMPLETE_CODE_MESSAGE));
        }
        // When / Then: an empty or malformed email is refused with the 001 messages
        verify("", "123456").andExpect(jsonPath("$.fields.email[0]").value(EmailRules.MISSING_MESSAGE));
        verify("not-an-email", "123456").andExpect(jsonPath("$.fields.email[0]").value(EmailRules.INVALID_MESSAGE));
    }

    private static String at(Duration fromStart) {
        return MutableClock.START.plus(fromStart).toString();
    }

    /** A 6-digit code that is not {@code code}. */
    private static String otherThan(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }
}
