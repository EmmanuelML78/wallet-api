package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sends outbox messages to a broker.
 *
 * <p>Returns the ids the broker accepted. Messages left out stay pending and are
 * retried on the next run; throwing leaves the whole batch pending.
 */
@FunctionalInterface
public interface OutboxPublisher {

    Set<UUID> publish(List<OutboxMessage> messages);
}
