package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import java.time.Instant;
import java.util.UUID;

/** A pending outbox row, as handed to a publisher. {@code payload} is already JSON. */
public record OutboxMessage(UUID id, String eventType, UUID aggregateId, String payload, Instant occurredAt) {
}
