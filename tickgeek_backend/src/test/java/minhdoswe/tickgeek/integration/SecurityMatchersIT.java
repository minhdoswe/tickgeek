package minhdoswe.tickgeek.integration;

import org.junit.jupiter.api.Test;

import minhdoswe.tickgeek.support.AbstractIntegrationTest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Only the code request and code check endpoints and the health check are public; everything else
 * is denied (specs/001-request-code/research.md R17, specs/003-validate-code/research.md R16).
 */
class SecurityMatchersIT extends AbstractIntegrationTest {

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
     * Proves every endpoint not listed in SecurityConfig's public lists is refused, so a new
     * endpoint stays closed until someone opens it on purpose.
     * <p>
     * Cases: GET on the public paths, /api/events, /actuator and / → 403
     * (specs/001-request-code/research.md R17).
     */
    @Test
    void everythingElseIsDenied() throws Exception {
        // When / Then: the public paths with the wrong method (GET, not POST) are denied
        mockMvc.perform(get("/api/auth/code-requests")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/auth/code-verifications")).andExpect(status().isForbidden());
        // When / Then: other API paths, actuator and the root are denied
        mockMvc.perform(get("/api/events")).andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator")).andExpect(status().isForbidden());
        mockMvc.perform(get("/")).andExpect(status().isForbidden());
    }
}
