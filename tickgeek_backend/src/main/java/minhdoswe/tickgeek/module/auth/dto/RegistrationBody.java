package minhdoswe.tickgeek.module.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** The names carry no annotations: NameRules owns their messages (specs/004-complete-registration/research.md R9). */
public record RegistrationBody(
        @NotBlank(message = TokenRules.MISSING_MESSAGE) String registrationToken,
        String firstName,
        String lastName) {
}
