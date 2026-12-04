package minhdoswe.tickgeek.integration;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/auth/token-refreshes: rotation, grace and the theft alarm (specs/004-complete-registration/research.md R2–R4). */
class TokenRefreshEndpointIT extends AbstractSessionIT {

    private static final String ANA = "ana@example.com";

    /**
     * Proves a renewal replaces the refresh token and gives it 7 days from now, in the same chain.
     * <p>
     * Cases: live token one day after sign-in → 200 with no outcome and a different refresh token
     * expiring now + 7 d; old row replaced_at set; both rows share chain_id (spec FR-012, SC-007).
     */
    @Test
    void rotatesTheRefreshTokenAndSlidesTheExpiry() throws Exception {
        // Given: a signed-in account, one day later
        insertUser(ANA);
        String original = refreshToken(ANA);
        clock.advance(Duration.ofDays(1));
        Instant now = clock.instant();

        // When: the session is renewed
        String json = body(refresh(original)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").doesNotExist())
                .andExpect(jsonPath("$.refreshTokenExpiresAt").value(now.plus(Duration.ofDays(7)).toString())));

        // Then: a new token in the same chain, and the old one marked replaced
        assertThat(JsonPath.<String>read(json, "$.refreshToken")).isNotEqualTo(original);
        assertThat(count("SELECT count(*) FROM refresh_tokens")).isEqualTo(2);
        assertThat(count("SELECT count(DISTINCT chain_id) FROM refresh_tokens")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE replaced_at IS NOT NULL")).isEqualTo(1);
    }

    /**
     * Proves a replaced token still works for 30 s, so a second tab isn't signed out, and that using
     * it later revokes the whole chain but no other sign-in.
     * <p>
     * Cases: old token 10 s after rotation → 200; 31 s after → 401 REFRESH_REJECTED, every row of
     * the chain revoked; another sign-in's row untouched (spec FR-012a, SC-009).
     */
    @Test
    void allowsReuseWithinTheGraceAndRevokesTheChainAfter() throws Exception {
        // Given: two sign-ins of one account, and the first one renewed
        insertUser(ANA);
        String original = refreshToken(ANA);
        clock.advance(PAST_COOLDOWN);
        refreshToken(ANA);
        refresh(original).andExpect(status().isOk());

        // When / Then: the replaced token works 10 s later
        clock.advance(Duration.ofSeconds(10));
        refresh(original).andExpect(status().isOk());

        // When / Then: 31 s after the rotation it is refused and its chain revoked
        clock.advance(Duration.ofSeconds(21));
        refresh(original)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("REFRESH_REJECTED"));
        String chain = "(SELECT chain_id FROM refresh_tokens ORDER BY id LIMIT 1)";
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE chain_id = " + chain + " AND revoked_at IS NULL"))
                .isZero();
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE chain_id <> " + chain + " AND revoked_at IS NULL"))
                .isEqualTo(1);
    }

    /**
     * Proves revoked, expired and unknown tokens can't renew a session.
     * <p>
     * Cases: signed-out token; token 7 days after issue; unknown token → 401 REFRESH_REJECTED.
     */
    @Test
    void refusesRevokedExpiredAndUnknownTokens() throws Exception {
        // Given: a token that is signed out
        insertUser(ANA);
        String revoked = refreshToken(ANA);
        signOut(revoked).andExpect(status().isNoContent());
        refresh(revoked).andExpect(status().isUnauthorized());

        // Given / When / Then: a token past its 7 days is refused
        clock.advance(PAST_COOLDOWN);
        String expiring = refreshToken(ANA);
        clock.advance(Duration.ofDays(7));
        refresh(expiring).andExpect(status().isUnauthorized());

        // When / Then: an unknown token is refused
        refresh("x".repeat(43)).andExpect(status().isUnauthorized());
    }
}
