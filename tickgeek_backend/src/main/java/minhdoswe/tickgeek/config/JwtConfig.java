package minhdoswe.tickgeek.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Signs access tokens with HS256 (specs/003-validate-code/research.md R6). */
@Configuration
public class JwtConfig {

    private static final String KEY_ALGORITHM = "HmacSHA256";

    @Bean
    public JwtEncoder jwtEncoder(TokenProperties properties) {
        return NimbusJwtEncoder.withSecretKey(signingKey(properties.jwtSecret()))
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    public static SecretKey signingKey(String secret) {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), KEY_ALGORITHM);
    }
}
