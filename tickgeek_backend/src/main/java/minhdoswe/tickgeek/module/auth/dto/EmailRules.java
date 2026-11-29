package minhdoswe.tickgeek.module.auth.dto;

/** Email validation limits and messages shared by every auth request body. */
public final class EmailRules {

    public static final int MAX_LENGTH = 254;
    public static final String MISSING_MESSAGE = "Enter your email address.";
    public static final String INVALID_MESSAGE = "Enter a valid email address, like name@example.com.";
    public static final String TOO_LONG_MESSAGE = "Email addresses can have at most " + MAX_LENGTH + " characters.";

    private EmailRules() {
    }
}
