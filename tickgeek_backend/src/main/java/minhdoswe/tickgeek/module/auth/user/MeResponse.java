package minhdoswe.tickgeek.module.auth.user;

import java.util.UUID;

public record MeResponse(UUID id, String email, String firstName, String lastName) {
}
