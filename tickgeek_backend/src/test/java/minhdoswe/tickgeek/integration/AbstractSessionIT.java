package minhdoswe.tickgeek.integration;

import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Helpers for the name step and sessions: tokens from a real code check, and the new endpoints. */
abstract class AbstractSessionIT extends AbstractCodeVerificationIT {

    protected static final String LOOKUP_PATH = "/api/auth/registration-lookups";
    protected static final String REGISTER_PATH = "/api/auth/registrations";
    protected static final String REFRESH_PATH = "/api/auth/token-refreshes";
    protected static final String SIGN_OUT_PATH = "/api/auth/sign-outs";

    /** A registration token for an email with no account, from a correct code. */
    protected String registrationToken(String email) throws Exception {
        String json = body(verify(email, liveCode(email)).andExpect(status().isOk()));
        return JsonPath.read(json, "$.registrationToken");
    }

    /** A refresh token for an existing account, from a correct code (a new chain). */
    protected String refreshToken(String email) throws Exception {
        String json = body(verify(email, liveCode(email)).andExpect(status().isOk()));
        return JsonPath.read(json, "$.refreshToken");
    }

    protected ResultActions lookup(String token) throws Exception {
        return postJson(LOOKUP_PATH, "{\"registrationToken\":\"%s\"}".formatted(token));
    }

    protected ResultActions register(String token, String firstName, String lastName) throws Exception {
        return postJson(REGISTER_PATH, "{\"registrationToken\":\"%s\",\"firstName\":\"%s\",\"lastName\":\"%s\"}"
                .formatted(token, firstName, lastName));
    }

    protected ResultActions refresh(String token) throws Exception {
        return postJson(REFRESH_PATH, "{\"refreshToken\":\"%s\"}".formatted(token));
    }

    protected ResultActions signOut(String token) throws Exception {
        return postJson(SIGN_OUT_PATH, "{\"refreshToken\":\"%s\"}".formatted(token));
    }

    protected String registrationStatus(String email) {
        return jdbc.queryForObject(
                "SELECT status FROM pending_registrations WHERE email = ? ORDER BY id DESC LIMIT 1", String.class, email);
    }

    protected void block(String word) {
        jdbc.update("INSERT INTO blocked_name_words (word) VALUES (?)", word);
    }
}
