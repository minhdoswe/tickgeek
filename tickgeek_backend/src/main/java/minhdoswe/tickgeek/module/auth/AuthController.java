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


@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final CodeRequestService codeRequests;
    private final CodeVerificationService codeVerifications;
    private final RequestSourceResolver sources;

    public AuthController(CodeRequestService codeRequests, CodeVerificationService codeVerifications,
            RequestSourceResolver sources) {
        this.codeRequests = codeRequests;
        this.codeVerifications = codeVerifications;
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
}
