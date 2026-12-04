package minhdoswe.tickgeek.integration;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/auth/sign-outs (specs/004-complete-registration/research.md R12). */
class SignOutEndpointIT extends AbstractSessionIT {

    private static final String ANA = "ana@example.com";

    /**
     * Proves sign-out ends every token of this device, including an older one in the chain, and
     * leaves other devices signed in.
     * <p>
     * Cases: two sign-ins, the first renewed once; sign out with the newest token of the first →
     * 204; both rows of that chain revoked; the other chain untouched (spec FR-013, SC-008).
     */
    @Test
    void revokesTheDevicesChainOnly() throws Exception {
        // Given: two devices, the first renewed once
        insertUser(ANA);
        String first = refreshToken(ANA);
        clock.advance(PAST_COOLDOWN);
        refreshToken(ANA);
        String renewed = JsonPath.read(body(refresh(first).andExpect(status().isOk())), "$.refreshToken");

        // When: the first device signs out
        signOut(renewed).andExpect(status().isNoContent());

        // Then: its chain is revoked and the other device's isn't
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE revoked_at IS NOT NULL")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE revoked_at IS NULL")).isEqualTo(1);
        refresh(first).andExpect(status().isUnauthorized());
    }

    /**
     * Proves signing out twice, or with an unknown token, is harmless.
     * <p>
     * Cases: unknown token → 204; already revoked token → 204.
     */
    @Test
    void acceptsUnknownAndRevokedTokens() throws Exception {
        // Given: a signed-out token
        insertUser(ANA);
        String token = refreshToken(ANA);
        signOut(token).andExpect(status().isNoContent());

        // When / Then: signing out again and with an unknown token both succeed
        signOut(token).andExpect(status().isNoContent());
        signOut("x".repeat(43)).andExpect(status().isNoContent());
    }
}
