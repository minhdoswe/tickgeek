package minhdoswe.tickgeek.module.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import minhdoswe.tickgeek.common.EmailAddress;

public record CodeVerificationBody(
        @NotBlank(message = EmailRules.MISSING_MESSAGE)
        @Email(message = EmailRules.INVALID_MESSAGE)
        @Size(max = EmailRules.MAX_LENGTH, message = EmailRules.TOO_LONG_MESSAGE)
        String email,

        @NotNull(message = CodeVerificationBody.INCOMPLETE_CODE_MESSAGE)
        @Pattern(regexp = CodeVerificationBody.SIX_DIGITS, message = CodeVerificationBody.INCOMPLETE_CODE_MESSAGE)
        String code) {

    public static final String INCOMPLETE_CODE_MESSAGE = "Enter the full 6-digit code.";
    static final String SIX_DIGITS = "^[0-9]{6}$";

    public CodeVerificationBody {
        email = EmailAddress.normalize(email);
    }
}
