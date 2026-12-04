package minhdoswe.tickgeek.module.auth.dto;

import java.time.Instant;

public record RegistrationLookupResponse(String email, Instant registrationExpiresAt) {
}
