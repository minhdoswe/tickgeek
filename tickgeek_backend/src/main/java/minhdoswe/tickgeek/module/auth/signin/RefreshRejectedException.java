package minhdoswe.tickgeek.module.auth.signin;

import org.springframework.http.HttpStatus;

import minhdoswe.tickgeek.common.ApiException;

/** A refresh token that can't renew the session (specs/004-complete-registration/contracts/auth-api.md). */
public class RefreshRejectedException extends ApiException {

    public static final String REFRESH_REJECTED = "REFRESH_REJECTED";
    public static final String MESSAGE = "Your session has ended. Sign in again.";

    public RefreshRejectedException() {
        super(HttpStatus.UNAUTHORIZED, REFRESH_REJECTED, MESSAGE);
    }
}
