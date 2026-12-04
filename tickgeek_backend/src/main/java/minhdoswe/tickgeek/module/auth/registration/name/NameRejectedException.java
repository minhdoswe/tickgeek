package minhdoswe.tickgeek.module.auth.registration.name;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;

import minhdoswe.tickgeek.common.ApiException;
import minhdoswe.tickgeek.common.GlobalExceptionHandler;

/** One or both names were refused; the messages go under their boxes (specs/004-complete-registration/research.md R11). */
public class NameRejectedException extends ApiException {

    public NameRejectedException(Map<String, List<String>> fields) {
        super(HttpStatus.BAD_REQUEST, GlobalExceptionHandler.VALIDATION_FAILED,
                GlobalExceptionHandler.VALIDATION_MESSAGE, fields);
    }
}
