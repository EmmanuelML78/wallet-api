package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Outbox relay settings. Only bound when {@code wallet.outbox.relay.enabled=true}.
 *
 * @param relay       how often and how much the relay publishes
 * @param eventbridge where events go; {@code region} and {@code endpoint} are
 *                    optional and fall back to the AWS SDK defaults (the endpoint
 *                    is only overridden for emulators such as LocalStack)
 */
@Validated
@ConfigurationProperties("wallet.outbox")
public record OutboxProperties(@Valid @NotNull Relay relay, @Valid @NotNull EventBridge eventbridge) {

    public record Relay(boolean enabled, @NotNull Duration interval, @Min(1) @Max(1000) int batchSize) {
    }

    public record EventBridge(@NotBlank String busName, @NotBlank String source, String region, String endpoint) {
    }
}
