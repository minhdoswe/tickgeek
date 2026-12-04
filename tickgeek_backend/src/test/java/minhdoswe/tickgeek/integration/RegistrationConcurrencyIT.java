package minhdoswe.tickgeek.integration;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Two submits of one registration token run one at a time under the email lock (specs/004-complete-registration/research.md R8). */
class RegistrationConcurrencyIT extends AbstractSessionIT {

    /**
     * Proves a double click or two tabs can't create two accounts.
     * <p>
     * Cases: 2 parallel submits of one token → one 200 and one 400; one account (spec FR-010, SC-004).
     */
    @Test
    void parallelSubmitsCreateOneAccount() throws Exception {
        // Given: a registration token
        String token = registrationToken("bo@example.com");

        // When: it is submitted twice at once
        List<Integer> statuses = CodeRequestConcurrencyIT.runInParallel(
                2, i -> register(token, "Bo", "Nguyen").andReturn().getResponse().getStatus());

        // Then: one wins and one account exists
        assertThat(statuses).containsExactlyInAnyOrder(200, 400);
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(1);
    }
}
