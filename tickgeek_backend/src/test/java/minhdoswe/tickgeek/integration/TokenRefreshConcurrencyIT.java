package minhdoswe.tickgeek.integration;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Two tabs renewing with the same refresh token at once (specs/004-complete-registration/research.md R4). */
class TokenRefreshConcurrencyIT extends AbstractSessionIT {

    /**
     * Proves two tabs renewing at the same moment both stay signed in.
     * <p>
     * Cases: 2 parallel renewals of one token → both 200; two new rows in the chain; the old row
     * replaced once (spec edge case "Two tabs renew").
     */
    @Test
    void parallelRenewalsBothSucceed() throws Exception {
        // Given: a signed-in account
        insertUser("ana@example.com");
        String token = refreshToken("ana@example.com");

        // When: two renewals run at once
        List<Integer> statuses = CodeRequestConcurrencyIT.runInParallel(
                2, i -> refresh(token).andReturn().getResponse().getStatus());

        // Then: both succeed, in one chain
        assertThat(statuses).containsExactly(200, 200);
        assertThat(count("SELECT count(*) FROM refresh_tokens")).isEqualTo(3);
        assertThat(count("SELECT count(DISTINCT chain_id) FROM refresh_tokens")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE replaced_at IS NOT NULL")).isEqualTo(1);
    }
}
