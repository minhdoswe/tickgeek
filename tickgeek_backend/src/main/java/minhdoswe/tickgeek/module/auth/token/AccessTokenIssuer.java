package minhdoswe.tickgeek.module.auth.token;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import minhdoswe.tickgeek.config.TokenProperties;

/** Stateless access tokens: only iss, sub, iat and exp (specs/003-validate-code/research.md R6). */
@Component
public class AccessTokenIssuer {

    public static final String ISSUER = "tickgeek";
    /** Explicit, because the encoder's default header is RS256. */
    private static final JwsHeader HEADER = JwsHeader.with(MacAlgorithm.HS256).build();

    private final JwtEncoder encoder;
    private final TokenProperties properties;

    public AccessTokenIssuer(JwtEncoder encoder, TokenProperties properties) {
        this.encoder = encoder;
        this.properties = properties;
    }

    public Jwt issue(UUID userId, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTtl()))
                .build();
        return encoder.encode(JwtEncoderParameters.from(HEADER, claims));
    }
}
