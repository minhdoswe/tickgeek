package minhdoswe.tickgeek.module.auth.token;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenHasherTest {

    private final TokenHasher hasher = new TokenHasher();

    /**
     * Proves a token is stored as its SHA-256, so the stored value can be matched later but can't
     * be turned back into a working token.
     * <p>
     * Cases: "abc" → the published SHA-256 test vector; the same input hashes the same
     * (specs/003-validate-code/research.md R7).
     */
    @Test
    void hashesWithSha256Hex() {
        // When / Then: the standard test vector matches
        assertThat(hasher.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        // When / Then: hashing is repeatable
        assertThat(hasher.hash("token")).isEqualTo(hasher.hash("token")).hasSize(64);
    }
}
