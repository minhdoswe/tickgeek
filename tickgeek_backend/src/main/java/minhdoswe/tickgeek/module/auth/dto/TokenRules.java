package minhdoswe.tickgeek.module.auth.dto;

/** The message for a request body without its token. Only a broken client sends one. */
public final class TokenRules {

    public static final String MISSING_MESSAGE = "The token is missing.";

    private TokenRules() {
    }
}
