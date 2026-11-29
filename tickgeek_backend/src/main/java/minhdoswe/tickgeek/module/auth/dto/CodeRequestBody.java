package minhdoswe.tickgeek.module.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import minhdoswe.tickgeek.common.EmailAddress;

public record CodeRequestBody(
        @NotBlank(message = EmailRules.MISSING_MESSAGE)
        @Email(message = EmailRules.INVALID_MESSAGE)
        @Size(max = EmailRules.MAX_LENGTH, message = EmailRules.TOO_LONG_MESSAGE)
        String email) {

    public CodeRequestBody {
        email = EmailAddress.normalize(email);
    }
}
