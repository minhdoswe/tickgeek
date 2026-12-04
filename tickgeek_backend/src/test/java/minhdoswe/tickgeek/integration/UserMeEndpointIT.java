package minhdoswe.tickgeek.integration;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.ResultActions;

import minhdoswe.tickgeek.config.JwtConfig;
import minhdoswe.tickgeek.module.auth.token.AccessTokenIssuer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/users/me, the first endpoint that needs an access token (specs/004-complete-registration/research.md R6). */
class UserMeEndpointIT extends AbstractCodeVerificationIT {

    private static final String ME_PATH = "/api/users/me";
    private static final String OTHER_SECRET = "another-jwt-secret-at-least-32-bytes";

    @Autowired
    private AccessTokenIssuer accessTokens;

    /**
     * Proves a signed-in user gets their own account, so the main page can greet them by name.
     * <p>
     * Cases: valid token → 200 with id, email, firstName and lastName (spec FR-011).
     */
    @Test
    void returnsTheSignedInAccount() throws Exception {
        // Given: an account and a token for it
        UUID id = insertUser("ana@example.com");
        String token = accessTokens.issue(id, clock.instant()).getTokenValue();

        // When / Then: the account is returned
        me(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.email").value("ana@example.com"))
                .andExpect(jsonPath("$.firstName").value("Ana"))
                .andExpect(jsonPath("$.lastName").value("Nguyen"));
    }

    /**
     * Proves the endpoint refuses callers without a token it issued itself.
     * <p>
     * Cases: no header; a token signed with another secret; a token with another issuer → 401
     * (specs/004-complete-registration/research.md R6).
     */
    @Test
    void refusesMissingOrForeignTokens() throws Exception {
        // Given: an account
        UUID id = insertUser("ana@example.com");

        // When / Then: no token is refused
        mockMvc.perform(get(ME_PATH)).andExpect(status().isUnauthorized());
        // When / Then: a token signed with another key is refused
        me(foreignToken(OTHER_SECRET, AccessTokenIssuer.ISSUER, id)).andExpect(status().isUnauthorized());
        // When / Then: a token from another issuer is refused
        me(foreignToken(JWT_SECRET, "someone-else", id))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Proves an expired access token stops working, checked against the same clock that issued it.
     * <p>
     * Cases: token issued now, clock moved 10 min + 2 min (past expiry and the default clock skew)
     * → 401 (specs/003-validate-code/research.md R6).
     */
    @Test
    void refusesAnExpiredToken() throws Exception {
        // Given: a token issued now
        UUID id = insertUser("ana@example.com");
        String token = accessTokens.issue(id, clock.instant()).getTokenValue();

        // When: the clock moves past its expiry and the allowed skew
        clock.advance(Duration.ofMinutes(12));

        // Then: it is refused
        me(token).andExpect(status().isUnauthorized());
    }

    /**
     * Proves a valid token for a deleted account ends the session.
     * <p>
     * Cases: account deleted after the token was issued → 401 ACCOUNT_NOT_FOUND
     * (specs/004-complete-registration/contracts/auth-api.md).
     */
    @Test
    void refusesATokenForADeletedAccount() throws Exception {
        // Given: a token for an account that is then deleted
        UUID id = insertUser("ana@example.com");
        String token = accessTokens.issue(id, clock.instant()).getTokenValue();
        jdbc.update("DELETE FROM users WHERE id = ?", id);

        // When / Then: the call is refused
        me(token)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"));
    }

    private ResultActions me(String token) throws Exception {
        return mockMvc.perform(get(ME_PATH).header("Authorization", "Bearer " + token));
    }

    private String foreignToken(String secret, String issuer, UUID subject) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer).subject(subject.toString()).issuedAt(now).expiresAt(now.plus(Duration.ofMinutes(10)))
                .build();
        return NimbusJwtEncoder.withSecretKey(JwtConfig.signingKey(secret)).algorithm(MacAlgorithm.HS256).build()
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
