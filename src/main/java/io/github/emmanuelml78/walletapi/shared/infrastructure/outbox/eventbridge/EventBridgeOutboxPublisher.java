package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox.eventbridge;

import io.github.emmanuelml78.walletapi.shared.infrastructure.outbox.OutboxMessage;
import io.github.emmanuelml78.walletapi.shared.infrastructure.outbox.OutboxPublisher;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequestEntry;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResultEntry;

/**
 * Publishes outbox messages to an EventBridge bus with {@code PutEvents}.
 *
 * <p>{@code PutEvents} accepts at most 10 entries per call and can partially
 * fail: the response has one result per entry, in the same order, and a failed
 * entry carries an error code. Only accepted entries are reported back, so the
 * relay keeps the rest pending.
 */
public class EventBridgeOutboxPublisher implements OutboxPublisher {

    static final int MAX_ENTRIES_PER_CALL = 10;

    private static final Logger log = LoggerFactory.getLogger(EventBridgeOutboxPublisher.class);

    private final EventBridgeClient client;
    private final String busName;
    private final String source;

    public EventBridgeOutboxPublisher(EventBridgeClient client, String busName, String source) {
        this.client = client;
        this.busName = busName;
        this.source = source;
    }

    @Override
    public Set<UUID> publish(List<OutboxMessage> messages) {
        Set<UUID> accepted = new HashSet<>();
        for (int from = 0; from < messages.size(); from += MAX_ENTRIES_PER_CALL) {
            List<OutboxMessage> chunk = messages.subList(from, Math.min(from + MAX_ENTRIES_PER_CALL, messages.size()));
            List<PutEventsRequestEntry> entries = chunk.stream().map(this::toEntry).toList();
            List<PutEventsResultEntry> results = client.putEvents(request -> request.entries(entries)).entries();
            for (int i = 0; i < chunk.size(); i++) {
                PutEventsResultEntry result = results.get(i);
                if (result.errorCode() == null) {
                    accepted.add(chunk.get(i).id());
                } else {
                    log.warn("EventBridge rejected outbox event {}: {} {}", chunk.get(i).id(), result.errorCode(),
                            result.errorMessage());
                }
            }
        }
        return accepted;
    }

    private PutEventsRequestEntry toEntry(OutboxMessage message) {
        return PutEventsRequestEntry.builder()
                .eventBusName(busName)
                .source(source)
                .detailType(message.eventType())
                .detail(message.payload())
                .time(message.occurredAt())
                .build();
    }
}
