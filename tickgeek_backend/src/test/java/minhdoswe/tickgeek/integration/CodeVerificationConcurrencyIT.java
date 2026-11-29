package minhdoswe.tickgeek.integration;

import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.Test;

import minhdoswe.tickgeek.module.auth.code.CodeRejectedException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Parallel checks for one email run one at a time under the email lock, so a code is used once
 * and exactly the allowed number of wrong tries is counted (specs/003-validate-code/research.md R2).
 */
class CodeVerificationConcurrencyIT extends AbstractCodeVerificationIT {

    private static final String ANA = "ana@example.com";
    private static final int PARALLEL_WRONG_TRIES = 8;

    /**
     * Proves a double click or two tabs can't use one code twice.
     * <p>
     * Cases: 2 parallel correct submits → one 200 and one 400; one refresh_tokens row; the code
     * USED (spec Edge Cases, FR-007).
     */
    @Test
    void parallelCorrectSubmitsSucceedOnce() throws Exception {
        // Given: an account and a live code
        insertUser(ANA);
        String code = liveCode(ANA);

        // When: the right code is submitted twice at once
        List<Integer> statuses = CodeRequestConcurrencyIT.runInParallel(2, i -> status(ANA, code, null));

        // Then: one wins, one is refused, and only one sign-in was recorded
        assertThat(statuses).containsExactlyInAnyOrder(200, 400);
        assertThat(count("SELECT count(*) FROM refresh_tokens")).isEqualTo(1);
        assertThat(codeStatus(ANA)).isEqualTo("USED");
    }

    /**
     * Proves parallel guessing can't get more than the allowed wrong tries.
     * <p>
     * Cases: 8 parallel wrong submits → attempt_count 5, INVALIDATED, exactly one
     * CODE_ATTEMPTS_EXCEEDED, the rest INVALID_CODE (spec SC-002).
     */
    @Test
    void parallelWrongSubmitsCountExactlyTheLimit() throws Exception {
        // Given: a live code
        String code = liveCode(ANA);
        String wrong = code.equals("000000") ? "111111" : "000000";
        Queue<String> bodies = new ConcurrentLinkedQueue<>();

        // When: 8 wrong codes are submitted at once
        List<Integer> statuses = CodeRequestConcurrencyIT.runInParallel(
                PARALLEL_WRONG_TRIES, i -> status(ANA, wrong, bodies));

        // Then: all are refused, exactly 5 were counted, and one reported the limit
        assertThat(statuses).containsOnly(400);
        assertThat(attemptCount(ANA)).isEqualTo(5);
        assertThat(codeStatus(ANA)).isEqualTo("INVALIDATED");
        assertThat(bodies).filteredOn(body -> body.contains(CodeRejectedException.ATTEMPTS_EXCEEDED)).hasSize(1);
        assertThat(bodies).filteredOn(body -> body.contains(CodeRejectedException.INVALID_CODE))
                .hasSize(PARALLEL_WRONG_TRIES - 1);
    }

    private int status(String email, String code, Queue<String> bodies) throws Exception {
        var response = verify(email, code).andReturn().getResponse();
        if (bodies != null) {
            bodies.add(response.getContentAsString());
        }
        return response.getStatus();
    }
}
