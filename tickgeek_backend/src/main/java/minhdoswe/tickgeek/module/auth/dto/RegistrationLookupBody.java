package minhdoswe.tickgeek.module.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record RegistrationLookupBody(@NotBlank(message = TokenRules.MISSING_MESSAGE) String registrationToken) {
}
