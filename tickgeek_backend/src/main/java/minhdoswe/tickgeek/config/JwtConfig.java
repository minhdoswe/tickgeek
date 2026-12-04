package minhdoswe.tickgeek.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import minhdoswe.tickgeek.module.auth.token.AccessTokenIssuer;

/**
 * Signs and verifies access tokens with HS256 (specs/003-validate-code/research.md R6,
 * specs/004-complete-registration/research.md R6).
 */
@Configuration
public class JwtConfig {

    private static final String KEY_ALGORITHM = "HmacSHA256";

    @Bean
    public JwtEncoder jwtEncoder(TokenProperties properties) {
        return NimbusJwtEncoder.withSecretKey(signingKey(properties.jwtSecret()))
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    /**
     * Checks the signature, the issuer and the expiry. The expiry is checked against the app's
     * clock, the same one that issues the tokens, not a separate system clock.
     */
    @Bean
    public JwtDecoder jwtDecoder(TokenProperties properties, Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(signingKey(properties.jwtSecret()))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator();
        timestamps.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                timestamps, new JwtIssuerValidator(AccessTokenIssuer.ISSUER)));
        return decoder;
    }

    public static SecretKey signingKey(String secret) {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), KEY_ALGORITHM);
    }
}
