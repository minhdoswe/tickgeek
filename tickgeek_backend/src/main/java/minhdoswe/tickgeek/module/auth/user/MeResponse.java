package minhdoswe.tickgeek.module.auth.user;

import java.util.UUID;

/** The signed-in account, for the main page (specs/004-complete-registration/contracts/auth-api.md). */
public record MeResponse(UUID id, String email, String firstName, String lastName) {
}
