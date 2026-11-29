package minhdoswe.tickgeek.module.auth.token;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import minhdoswe.tickgeek.config.JwtConfig;
import minhdoswe.tickgeek.config.TokenProperties;
import minhdoswe.tickgeek.support.TestProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccessTokenIssuerTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    private static final UUID USER_ID = UUID.fromString("0193f0b2-0000-7000-8000-000000000001");
    private static final String OTHER_SECRET = "another-jwt-secret-at-least-32-bytes";

    private final TokenProperties properties = TestProperties.tokens();
    private final AccessTokenIssuer issuer =
            new AccessTokenIssuer(new JwtConfig().jwtEncoder(properties), properties);

    /**
     * Proves an access token is an HS256 JWT that carries only who signed in and when it expires,
     * so it can be checked without a database lookup and leaks no personal data.
     * <p>
     * Cases: header alg HS256; claims exactly iss = tickgeek, sub = user id, iat = now,
     * exp = now + 10 min (specs/003-validate-code/research.md R6, plan.md OQ5).
     */
    @Test
    void signsOnlyTheAgreedClaims() {
        // When: a token is issued
        Jwt issued = issuer.issue(USER_ID, NOW);

        // Then: it decodes with the same secret and holds exactly the agreed claims
        Jwt decoded = decoder(properties.jwtSecret()).decode(issued.getTokenValue());
        assertThat(decoded.getHeaders()).containsEntry("alg", "HS256");
        assertThat(decoded.getClaims()).containsOnlyKeys("iss", "sub", "iat", "exp");
        assertThat(decoded.getClaimAsString("iss")).isEqualTo(AccessTokenIssuer.ISSUER);
        assertThat(decoded.getSubject()).isEqualTo(USER_ID.toString());
        assertThat(decoded.getIssuedAt()).isEqualTo(NOW);
        assertThat(decoded.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    }

    /**
     * Proves a token only verifies with the backend's own secret, so nobody can mint one with a
     * key of their own.
     * <p>
     * Cases: decode with a different 32-byte secret → rejected.
     */
    @Test
    void rejectsAnotherSecret() {
        // Given: a token signed with the configured secret
        String token = issuer.issue(USER_ID, NOW).getTokenValue();

        // When / Then: a decoder with a different secret refuses it
        assertThatThrownBy(() -> decoder(OTHER_SECRET).decode(token)).isInstanceOf(JwtException.class);
    }

    private static NimbusJwtDecoder decoder(String secret) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(JwtConfig.signingKey(secret))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator validator = new JwtTimestampValidator();
        validator.setClock(Clock.fixed(NOW, ZoneOffset.UTC));
        decoder.setJwtValidator(validator);
        return decoder;
    }
}
