package minhdoswe.tickgeek.module.auth.registration;

import org.springframework.http.HttpStatus;

import minhdoswe.tickgeek.common.ApiException;

public class RegistrationExpiredException extends ApiException {

    public static final String REGISTRATION_EXPIRED = "REGISTRATION_EXPIRED";
    public static final String MESSAGE = "Your sign-up has expired. Sign in again.";

    public RegistrationExpiredException() {
        super(HttpStatus.BAD_REQUEST, REGISTRATION_EXPIRED, MESSAGE);
    }
}
