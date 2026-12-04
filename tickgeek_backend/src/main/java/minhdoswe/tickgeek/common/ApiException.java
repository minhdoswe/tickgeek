package minhdoswe.tickgeek.common;

import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

import org.springframework.http.HttpStatus;

public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String error;
    private final Map<String, List<String>> fields;

    protected ApiException(HttpStatus status, String error, String message) {
        this(status, error, message, null);
    }

    /** For refusals that point at specific request fields, shown under each field. */
    protected ApiException(HttpStatus status, String error, String message, Map<String, List<String>> fields) {
        super(message);
        this.status = status;
        this.error = error;
        this.fields = fields;
    }

    public HttpStatus status() {
        return status;
    }

    public String error() {
        return error;
    }

    /** Messages per request field, or null when the refusal is not about fields. */
    public Map<String, List<String>> fields() {
        return fields;
    }

    public OptionalLong retryAfterSeconds() {
        return OptionalLong.empty();
    }
}
