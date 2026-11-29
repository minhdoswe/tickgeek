package minhdoswe.tickgeek.module.auth.code;

import org.springframework.http.HttpStatus;

import minhdoswe.tickgeek.common.ApiException;

/**
 * A refused code check. The same answer for known and unknown emails
 * (specs/003-validate-code/contracts/auth-api.md).
 */
public class CodeRejectedException extends ApiException {

    public static final String INVALID_CODE = "INVALID_CODE";
    public static final String INVALID_CODE_MESSAGE = "That code is incorrect or has expired.";
    public static final String ATTEMPTS_EXCEEDED = "CODE_ATTEMPTS_EXCEEDED";
    public static final String ATTEMPTS_EXCEEDED_MESSAGE = "Too many incorrect tries. Request a new code.";

    private CodeRejectedException(String error, String message) {
        super(HttpStatus.BAD_REQUEST, error, message);
    }

    public static CodeRejectedException invalidCode() {
        return new CodeRejectedException(INVALID_CODE, INVALID_CODE_MESSAGE);
    }

    public static CodeRejectedException attemptsExceeded() {
        return new CodeRejectedException(ATTEMPTS_EXCEEDED, ATTEMPTS_EXCEEDED_MESSAGE);
    }
}
