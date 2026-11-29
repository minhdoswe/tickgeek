package minhdoswe.tickgeek.module.auth.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.stereotype.Component;

/**
 * The stored form of an opaque token. A plain SHA-256 is enough because the token is 256 random
 * bits, not a password (specs/003-validate-code/research.md R7).
 */
@Component
public class TokenHasher {

    private static final String ALGORITHM = "SHA-256";

    public String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance(ALGORITHM).digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(ALGORITHM + " is not available", exception);
        }
    }
}
