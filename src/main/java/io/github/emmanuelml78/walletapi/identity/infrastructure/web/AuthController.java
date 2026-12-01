package io.github.emmanuelml78.walletapi.identity.infrastructure.web;

import io.github.emmanuelml78.walletapi.identity.application.port.in.IssueTokenUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.in.IssueTokenUseCase.IssueTokenCommand;
import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import io.github.emmanuelml78.walletapi.identity.application.port.out.TokenIssuer.AccessToken;
import io.github.emmanuelml78.walletapi.identity.domain.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication")
@SecurityRequirements
class AuthController {

    private final RegisterUserUseCase registerUser;
    private final IssueTokenUseCase issueToken;

    AuthController(RegisterUserUseCase registerUser, IssueTokenUseCase issueToken) {
        this.registerUser = registerUser;
        this.issueToken = issueToken;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an account")
    UserResponse register(@Valid @RequestBody CredentialsRequest request) {
        User user = registerUser.register(new RegisterUserCommand(request.email(), request.password()));
        return new UserResponse(user.id(), user.email().value(), user.createdAt());
    }

    @PostMapping("/token")
    @Operation(summary = "Exchange email and password for a bearer token")
    TokenResponse token(@Valid @RequestBody CredentialsRequest request) {
        AccessToken token = issueToken.issue(new IssueTokenCommand(request.email(), request.password()));
        return new TokenResponse(token.value(), "Bearer", token.expiresAt());
    }

    record CredentialsRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password) {

        @Override
        public String toString() {
            return "CredentialsRequest[email=" + email + ", password=***]";
        }
    }

    record UserResponse(UUID id, String email, Instant createdAt) {
    }

    record TokenResponse(String accessToken, String tokenType, Instant expiresAt) {
    }
}
