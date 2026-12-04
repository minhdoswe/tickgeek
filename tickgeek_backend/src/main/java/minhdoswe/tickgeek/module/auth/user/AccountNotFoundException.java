package minhdoswe.tickgeek.module.auth.user;

import org.springframework.http.HttpStatus;

import minhdoswe.tickgeek.common.ApiException;

public class AccountNotFoundException extends ApiException {

    public static final String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";
    public static final String MESSAGE = "Your session has ended. Sign in again.";

    public AccountNotFoundException() {
        super(HttpStatus.UNAUTHORIZED, ACCOUNT_NOT_FOUND, MESSAGE);
    }
}
