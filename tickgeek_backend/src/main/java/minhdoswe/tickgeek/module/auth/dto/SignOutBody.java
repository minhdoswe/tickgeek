package minhdoswe.tickgeek.module.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record SignOutBody(@NotBlank(message = TokenRules.MISSING_MESSAGE) String refreshToken) {
}
