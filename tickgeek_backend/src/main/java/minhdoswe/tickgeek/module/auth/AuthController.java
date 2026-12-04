package minhdoswe.tickgeek.module.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import minhdoswe.tickgeek.common.RequestSourceResolver;
import minhdoswe.tickgeek.module.auth.code.CodeRequestService;
import minhdoswe.tickgeek.module.auth.code.CodeVerificationService;
import minhdoswe.tickgeek.module.auth.dto.CodeRequestBody;
import minhdoswe.tickgeek.module.auth.dto.CodeRequestResponse;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationBody;
import minhdoswe.tickgeek.module.auth.dto.CodeVerificationResponse;
import minhdoswe.tickgeek.module.auth.dto.RefreshBody;
import minhdoswe.tickgeek.module.auth.dto.RegistrationBody;
import minhdoswe.tickgeek.module.auth.dto.RegistrationLookupBody;
import minhdoswe.tickgeek.module.auth.dto.RegistrationLookupResponse;
import minhdoswe.tickgeek.module.auth.dto.SignOutBody;
import minhdoswe.tickgeek.module.auth.dto.TokenPair;
import minhdoswe.tickgeek.module.auth.registration.RegistrationService;
import minhdoswe.tickgeek.module.auth.signin.SignOutService;
import minhdoswe.tickgeek.module.auth.signin.TokenRefreshService;

/**
 * Sign-in, registration and session endpoints. Code verification and registration return the sealed
 * {@link CodeVerificationResponse}, so their JSON carries {@code outcome}. A refresh returns a bare {@link TokenPair}.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final CodeRequestService codeRequests;
    private final CodeVerificationService codeVerifications;
    private final RegistrationService registrations;
    private final TokenRefreshService tokenRefreshes;
    private final SignOutService signOuts;
    private final RequestSourceResolver sources;

    public AuthController(CodeRequestService codeRequests, CodeVerificationService codeVerifications,
            RegistrationService registrations, TokenRefreshService tokenRefreshes, SignOutService signOuts,
            RequestSourceResolver sources) {
        this.codeRequests = codeRequests;
        this.codeVerifications = codeVerifications;
        this.registrations = registrations;
        this.tokenRefreshes = tokenRefreshes;
        this.signOuts = signOuts;
        this.sources = sources;
    }

    @PostMapping("/code-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CodeRequestResponse requestCode(@Valid @RequestBody CodeRequestBody body, HttpServletRequest request) {
        return codeRequests.request(body.email(), sources.resolve(request));
    }

    @PostMapping("/code-verifications")
    public CodeVerificationResponse verifyCode(@Valid @RequestBody CodeVerificationBody body) {
        return codeVerifications.verify(body.email(), body.code());
    }

    @PostMapping("/registration-lookups")
    public RegistrationLookupResponse lookupRegistration(@Valid @RequestBody RegistrationLookupBody body) {
        return registrations.lookup(body.registrationToken());
    }

    @PostMapping("/registrations")
    public CodeVerificationResponse register(@Valid @RequestBody RegistrationBody body) {
        return registrations.complete(body.registrationToken(), body.firstName(), body.lastName());
    }

    @PostMapping("/token-refreshes")
    public TokenPair refreshTokens(@Valid @RequestBody RefreshBody body) {
        return tokenRefreshes.refresh(body.refreshToken());
    }

    @PostMapping("/sign-outs")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void signOut(@Valid @RequestBody SignOutBody body) {
        signOuts.signOut(body.refreshToken());
    }
}
