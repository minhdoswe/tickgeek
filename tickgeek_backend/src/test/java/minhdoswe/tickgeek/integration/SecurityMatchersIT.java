package minhdoswe.tickgeek.integration;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import minhdoswe.tickgeek.module.auth.token.AccessTokenIssuer;
import minhdoswe.tickgeek.support.AbstractIntegrationTest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The auth endpoints and the health check are public, GET /api/users/me needs an access token, and
 * everything else is denied (specs/001-request-code/research.md R17,
 * specs/003-validate-code/research.md R16, specs/004-complete-registration/research.md R6).
 */
class SecurityMatchersIT extends AbstractIntegrationTest {

    @Autowired
    private AccessTokenIssuer accessTokens;

    /**
     * Proves the code request endpoint works without a sign-in token, so a person who isn't
     * signed in yet can start signing in.
     * <p>
     * Cases: POST /api/auth/code-requests with no Authorization header → 202
     * (specs/001-request-code/research.md R17).
     */
    @Test
    void codeRequestNeedsNoToken() throws Exception {
        // When / Then: a request with no Authorization header is accepted
        requestCode("ana@x.com").andExpect(status().isAccepted());
    }

    /**
     * Proves the code check endpoint works without a sign-in token, because the caller has no
     * token until the code is checked.
     * <p>
     * Cases: POST /api/auth/code-verifications with no Authorization header and no live code →
     * 400 INVALID_CODE, not 403 (specs/003-validate-code/research.md R16).
     */
    @Test
    void codeVerificationNeedsNoToken() throws Exception {
        // When / Then: a request with no Authorization header reaches the check
        postJson("/api/auth/code-verifications", "{\"email\":\"ana@x.com\",\"code\":\"000000\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_CODE"));
    }

    /**
     * Proves the health check works without a sign-in token, so the host's probe and the
     * frontend's wake-up call can reach it.
     * <p>
     * Cases: GET /api/health with no Authorization header → 200 with status UP.
     */
    @Test
    void healthNeedsNoToken() throws Exception {
        // When / Then: a request with no Authorization header gets a healthy answer
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    /**
     * Proves the name step and session endpoints work without an access token, because they carry
     * their own token in the body.
     * <p>
     * Cases: registration lookup and registration with an unknown token → 400 REGISTRATION_EXPIRED;
     * token refresh with an unknown token → 401 REFRESH_REJECTED; sign-out → 204; none is 403
     * (specs/004-complete-registration/contracts/auth-api.md).
     */
    @Test
    void nameStepAndSessionEndpointsNeedNoAccessToken() throws Exception {
        // When / Then: each endpoint reaches its own check
        String token = "{\"registrationToken\":\"unknown\",\"firstName\":\"Bo\",\"lastName\":\"Nguyen\"}";
        postJson("/api/auth/registration-lookups", token)
                .andExpect(jsonPath("$.error").value("REGISTRATION_EXPIRED"));
        postJson("/api/auth/registrations", token)
                .andExpect(jsonPath("$.error").value("REGISTRATION_EXPIRED"));
        postJson("/api/auth/token-refreshes", "{\"refreshToken\":\"unknown\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("REFRESH_REJECTED"));
        postJson("/api/auth/sign-outs", "{\"refreshToken\":\"unknown\"}").andExpect(status().isNoContent());
    }

    /**
     * Proves the account endpoint needs a sign-in, and tells a caller without one to authenticate.
     * <p>
     * Cases: GET /api/users/me with no Authorization header → 401
     * (specs/004-complete-registration/research.md R6).
     */
    @Test
    void accountNeedsAnAccessToken() throws Exception {
        // When / Then: no token is refused as unauthenticated
        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    }

    /**
     * Proves a valid access token opens the account endpoint for GET only.
     * <p>
     * Cases: POST /api/users/me with a valid access token → 403. Without a token the same request
     * gets the 401 entry point, like every denied path (specs/004-complete-registration/research.md
     * R6).
     */
    @Test
    void accountAllowsOnlyGetEvenWithAToken() throws Exception {
        // Given: a valid access token; no account row is needed because the filter chain refuses the
        // request before any lookup
        String token = accessTokens.issue(UUID.randomUUID(), clock.instant()).getTokenValue();

        // When / Then: POST is still refused for a signed-in caller
        mockMvc.perform(post("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    /**
     * Proves every endpoint not listed in SecurityConfig's public lists is refused, so a new
     * endpoint stays closed until someone opens it on purpose.
     * <p>
     * Cases: anonymous GET on the public paths, /api/events, /actuator and / → 401. Since the
     * bearer-token filter was added (specs/004-complete-registration/research.md R6), an anonymous
     * caller gets its 401 entry point instead of 403 (specs/001-request-code/research.md R17).
     */
    @Test
    void everythingElseIsDenied() throws Exception {
        // When / Then: the public paths with the wrong method (GET, not POST) are denied
        mockMvc.perform(get("/api/auth/code-requests")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/code-verifications")).andExpect(status().isUnauthorized());
        // When / Then: other API paths, actuator and the root are denied
        mockMvc.perform(get("/api/events")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/")).andExpect(status().isUnauthorized());
    }
}
