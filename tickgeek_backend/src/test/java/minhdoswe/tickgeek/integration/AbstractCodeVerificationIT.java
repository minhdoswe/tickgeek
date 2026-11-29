package minhdoswe.tickgeek.integration;

import java.time.Duration;
import java.util.UUID;

import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import minhdoswe.tickgeek.support.AbstractIntegrationTest;

import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Helpers for checking codes end to end: accounts, live codes from the email, and the check call. */
abstract class AbstractCodeVerificationIT extends AbstractIntegrationTest {

    protected static final String VERIFY_PATH = "/api/auth/code-verifications";
    /** Moves past the 60 s resend cooldown, so the same email can get another code. */
    protected static final Duration PAST_COOLDOWN = Duration.ofSeconds(61);
    private static final Duration DELIVERY_TIMEOUT = Duration.ofSeconds(10);

    /** Inserts an account; nothing in this feature creates one (plan.md OQ1). */
    protected UUID insertUser(String email) {
        UUID id = UUID.fromString("0193f0b2-0000-7000-8000-00000000000" + (count("SELECT count(*) FROM users") + 1));
        jdbc.update("INSERT INTO users (id, email, first_name, last_name) VALUES (?, ?, 'Ana', 'Nguyen')", id, email);
        return id;
    }

    /** Requests a code, waits until its email was accepted (ACTIVE), and returns the plain code from that email. */
    protected String liveCode(String email) throws Exception {
        requestCode(email).andExpect(status().isAccepted());
        await().atMost(DELIVERY_TIMEOUT).until(() -> count(
                "SELECT count(*) FROM verification_codes WHERE email = ? AND status = 'ACTIVE'", email) == 1);
        return emailSender.calls().stream()
                .filter(sent -> sent.to().equals(email))
                .reduce((first, second) -> second)
                .map(sent -> JsonPath.<String>read(sent.payload(), "$.code"))
                .orElseThrow();
    }

    protected ResultActions verify(String email, String code) throws Exception {
        return postJson(VERIFY_PATH, "{\"email\":\"%s\",\"code\":\"%s\"}".formatted(email, code));
    }

    protected String codeStatus(String email) {
        return jdbc.queryForObject(
                "SELECT status FROM verification_codes WHERE email = ? ORDER BY id DESC LIMIT 1", String.class, email);
    }

    protected int attemptCount(String email) {
        return count("SELECT attempt_count FROM verification_codes WHERE email = ? ORDER BY id DESC LIMIT 1", email);
    }
}
