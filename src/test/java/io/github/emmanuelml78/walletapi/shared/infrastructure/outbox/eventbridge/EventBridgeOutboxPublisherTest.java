package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox.eventbridge;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.emmanuelml78.walletapi.shared.infrastructure.outbox.OutboxMessage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequestEntry;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResponse;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResultEntry;

class EventBridgeOutboxPublisherTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void sendsEachMessageAsAnEventBridgeEntry() {
        FakeEventBridge client = new FakeEventBridge(entry -> true);
        OutboxMessage message = message();

        Set<UUID> published = new EventBridgeOutboxPublisher(client, "wallet-events", "wallet-api")
                .publish(List.of(message));

        assertThat(published).containsExactly(message.id());
        PutEventsRequestEntry entry = client.requests.getFirst().entries().getFirst();
        assertThat(entry.eventBusName()).isEqualTo("wallet-events");
        assertThat(entry.source()).isEqualTo("wallet-api");
        assertThat(entry.detailType()).isEqualTo("MoneyDeposited");
        assertThat(entry.detail()).isEqualTo(message.payload());
        assertThat(entry.time()).isEqualTo(OCCURRED_AT);
    }

    @Test
    void splitsMessagesIntoBatchesOfTen() {
        FakeEventBridge client = new FakeEventBridge(entry -> true);
        List<OutboxMessage> messages = IntStream.range(0, 25).mapToObj(i -> message()).toList();

        Set<UUID> published = new EventBridgeOutboxPublisher(client, "wallet-events", "wallet-api").publish(messages);

        assertThat(client.requests).extracting(request -> request.entries().size()).containsExactly(10, 10, 5);
        assertThat(published).hasSize(25);
    }

    @Test
    void reportsOnlyTheEntriesEventBridgeAccepted() {
        OutboxMessage accepted = message();
        OutboxMessage rejected = message();
        FakeEventBridge client = new FakeEventBridge(entry -> !entry.detail().equals(rejected.payload()));

        Set<UUID> published = new EventBridgeOutboxPublisher(client, "wallet-events", "wallet-api")
                .publish(List.of(accepted, rejected));

        assertThat(published).containsExactly(accepted.id());
    }

    private static OutboxMessage message() {
        UUID id = UUID.randomUUID();
        return new OutboxMessage(id, "MoneyDeposited", UUID.randomUUID(),
                "{\"eventId\":\"" + id + "\",\"amount\":\"10.00\"}", OCCURRED_AT);
    }

    /** Answers like EventBridge: one result per entry, in order, with an error code when rejected. */
    private static final class FakeEventBridge implements EventBridgeClient {

        private final Predicate<PutEventsRequestEntry> accepts;
        private final List<PutEventsRequest> requests = new ArrayList<>();

        private FakeEventBridge(Predicate<PutEventsRequestEntry> accepts) {
            this.accepts = accepts;
        }

        @Override
        public PutEventsResponse putEvents(PutEventsRequest request) {
            requests.add(request);
            List<PutEventsResultEntry> results = request.entries().stream()
                    .map(entry -> accepts.test(entry)
                            ? PutEventsResultEntry.builder().eventId(UUID.randomUUID().toString()).build()
                            : PutEventsResultEntry.builder().errorCode("InternalFailure").errorMessage("boom").build())
                    .toList();
            int failed = (int) results.stream().filter(result -> result.errorCode() != null).count();
            return PutEventsResponse.builder().entries(results).failedEntryCount(failed).build();
        }

        @Override
        public String serviceName() {
            return "events";
        }

        @Override
        public void close() {
        }
    }
}
