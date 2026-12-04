package minhdoswe.tickgeek.module.auth.dto;

import java.time.Instant;

/** The access and refresh tokens of a session. Returned as is by a refresh, with no {@code outcome}. */
public record TokenPair(
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        Instant refreshTokenExpiresAt) {
}
