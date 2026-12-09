package io.github.emmanuelml78.walletapi.wallet.infrastructure.outbox;

import io.github.emmanuelml78.walletapi.shared.infrastructure.outbox.OutboxEventJpaEntity;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletEventOutbox;
import io.github.emmanuelml78.walletapi.wallet.domain.MoneyDeposited;
import io.github.emmanuelml78.walletapi.wallet.domain.MoneyTransferred;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletEvent;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stores wallet events in the outbox table, inside the caller's transaction.
 *
 * <p>The JSON payload is built from explicit message records instead of the
 * domain records: the payload is a public contract read by other services, so it
 * must not change by accident when a domain class is refactored. Amounts are
 * strings with two decimals so no consumer ever parses money as a float.
 *
 * <p>When the event is recorded inside a trace (an HTTP request, say), the
 * payload also carries its W3C {@code traceparent}, named as in the CloudEvents
 * distributed tracing extension. A consumer continues that trace, so one trace
 * shows the request and everything the event caused in other services.
 */
@Component
class WalletEventOutboxAdapter implements WalletEventOutbox {

    static final String AGGREGATE_TYPE = "wallet";

    private final EntityManager entityManager;
    private final JsonMapper json;
    private final Tracer tracer;
    private final Propagator propagator;

    WalletEventOutboxAdapter(EntityManager entityManager, JsonMapper json, Tracer tracer, Propagator propagator) {
        this.entityManager = entityManager;
        this.json = json;
        this.tracer = tracer;
        this.propagator = propagator;
    }

    @Override
    public void add(WalletEvent event) {
        String traceparent = currentTraceparent();
        Object message = switch (event) {
            case MoneyDeposited e -> new MoneyDepositedMessage(e.eventId(), "MoneyDeposited", e.occurredAt(),
                    e.depositId(), e.walletId().value(), e.ownerId(), e.amount().amount().toPlainString(),
                    e.amount().currency().getCurrencyCode(), traceparent);
            case MoneyTransferred e -> new MoneyTransferredMessage(e.eventId(), "MoneyTransferred", e.occurredAt(),
                    e.transferId(), e.sourceWalletId().value(), e.targetWalletId().value(),
                    e.sourceOwnerId(), e.targetOwnerId(),
                    e.amount().amount().toPlainString(), e.amount().currency().getCurrencyCode(), traceparent);
        };
        entityManager.persist(OutboxEventJpaEntity.pending(event.eventId(), AGGREGATE_TYPE, event.walletId().value(),
                event.getClass().getSimpleName(), json.writeValueAsString(message), event.occurredAt()));
    }

    /** The current trace in W3C form, or {@code null} outside a trace. */
    private String currentTraceparent() {
        TraceContext context = tracer.currentTraceContext().context();
        if (context == null) {
            return null;
        }
        // shortcut: only traceparent is kept, not tracestate; carry it too if a vendor needs it.
        Map<String, String> headers = new HashMap<>();
        propagator.inject(context, headers, Map::put);
        return headers.get("traceparent");
    }

    record MoneyDepositedMessage(UUID eventId, String eventType, Instant occurredAt, UUID depositId,
                                 UUID walletId, UUID ownerId, String amount, String currency,
                                 @JsonInclude(JsonInclude.Include.NON_NULL) String traceparent) {
    }

    record MoneyTransferredMessage(UUID eventId, String eventType, Instant occurredAt, UUID transferId,
                                   UUID sourceWalletId, UUID targetWalletId, UUID sourceOwnerId,
                                   UUID targetOwnerId, String amount, String currency,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) String traceparent) {
    }
}
