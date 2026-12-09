package io.github.emmanuelml78.walletapi.shared.infrastructure.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * JWT settings. Tokens are signed with an RSA private key ({@code privateKey}, a
 * PKCS#8 PEM). {@code generateKey} creates a throwaway key instead, for local runs
 * and tests only; without either the application refuses to start.
 */
@Validated
@ConfigurationProperties("wallet.security.jwt")
public record JwtProperties(
        String privateKey,
        boolean generateKey,
        @NotBlank String issuer,
        @NotNull Duration ttl) {
}
