package io.github.emmanuelml78.walletapi.wallet.infrastructure.outbox;

import io.github.emmanuelml78.walletapi.shared.infrastructure.outbox.OutboxEventJpaEntity;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletEventOutbox;
import io.github.emmanuelml78.walletapi.wallet.domain.MoneyDeposited;
import io.github.emmanuelml78.walletapi.wallet.domain.MoneyTransferred;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletEvent;
import jakarta.persistence.EntityManager;
import java.time.Instant;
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
 */
@Component
class WalletEventOutboxAdapter implements WalletEventOutbox {

    static final String AGGREGATE_TYPE = "wallet";

    private final EntityManager entityManager;
    private final JsonMapper json;

    WalletEventOutboxAdapter(EntityManager entityManager, JsonMapper json) {
        this.entityManager = entityManager;
        this.json = json;
    }

    @Override
    public void add(WalletEvent event) {
        Object message = switch (event) {
            case MoneyDeposited e -> new MoneyDepositedMessage(e.eventId(), "MoneyDeposited", e.occurredAt(),
                    e.depositId(), e.walletId().value(), e.ownerId(), e.amount().amount().toPlainString(),
                    e.amount().currency().getCurrencyCode());
            case MoneyTransferred e -> new MoneyTransferredMessage(e.eventId(), "MoneyTransferred", e.occurredAt(),
                    e.transferId(), e.sourceWalletId().value(), e.targetWalletId().value(),
                    e.sourceOwnerId(), e.targetOwnerId(),
                    e.amount().amount().toPlainString(), e.amount().currency().getCurrencyCode());
        };
        entityManager.persist(OutboxEventJpaEntity.pending(event.eventId(), AGGREGATE_TYPE, event.walletId().value(),
                event.getClass().getSimpleName(), json.writeValueAsString(message), event.occurredAt()));
    }

    record MoneyDepositedMessage(UUID eventId, String eventType, Instant occurredAt, UUID depositId,
                                 UUID walletId, UUID ownerId, String amount, String currency) {
    }

    record MoneyTransferredMessage(UUID eventId, String eventType, Instant occurredAt, UUID transferId,
                                   UUID sourceWalletId, UUID targetWalletId, UUID sourceOwnerId,
                                   UUID targetOwnerId, String amount, String currency) {
    }
}
