package io.github.emmanuelml78.walletapi.shared.infrastructure.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * JWT settings. The application refuses to start without a secret of at least
 * 32 bytes, which is the minimum key size for HMAC-SHA256.
 */
@Validated
@ConfigurationProperties("wallet.security.jwt")
public record JwtProperties(
        @NotBlank(message = "is required: set the JWT_SECRET environment variable")
        @Size(min = 32, message = "must be at least 32 characters")
        String secret,
        @NotBlank String issuer,
        @NotNull Duration ttl) {
}
