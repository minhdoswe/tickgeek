package minhdoswe.tickgeek.module.auth.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "outcome")
@JsonSubTypes({
    @JsonSubTypes.Type(value = CodeVerificationResponse.SignedIn.class, name = "SIGNED_IN"),
    @JsonSubTypes.Type(value = CodeVerificationResponse.RegistrationRequired.class, name = "REGISTRATION_REQUIRED"),
})
public sealed interface CodeVerificationResponse {

    record SignedIn(
            String accessToken,
            Instant accessTokenExpiresAt,
            String refreshToken,
            Instant refreshTokenExpiresAt) implements CodeVerificationResponse {

        public static SignedIn from(TokenPair tokens) {
            return new SignedIn(tokens.accessToken(), tokens.accessTokenExpiresAt(),
                    tokens.refreshToken(), tokens.refreshTokenExpiresAt());
        }
    }

    record RegistrationRequired(
            String email,
            String registrationToken,
            Instant registrationExpiresAt) implements CodeVerificationResponse {
    }
}
