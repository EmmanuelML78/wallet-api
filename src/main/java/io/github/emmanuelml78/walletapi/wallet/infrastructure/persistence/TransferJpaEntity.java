package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.Transfer;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

/** Persistence model for a transfer (append-only). */
@Entity
@Table(name = "transfers")
class TransferJpaEntity {

    @Id
    private UUID id;
    @Column(name = "source_wallet_id", nullable = false)
    private UUID sourceWalletId;
    @Column(name = "target_wallet_id", nullable = false)
    private UUID targetWalletId;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TransferJpaEntity() {
        // for JPA
    }

    static TransferJpaEntity from(Transfer transfer) {
        TransferJpaEntity entity = new TransferJpaEntity();
        entity.id = transfer.id();
        entity.sourceWalletId = transfer.sourceWalletId().value();
        entity.targetWalletId = transfer.targetWalletId().value();
        entity.amount = transfer.amount().amount();
        entity.currency = transfer.amount().currency().getCurrencyCode();
        entity.idempotencyKey = transfer.idempotencyKey().value();
        entity.createdAt = transfer.createdAt();
        return entity;
    }

    Transfer toDomain() {
        return new Transfer(id, new WalletId(sourceWalletId), new WalletId(targetWalletId),
                money(amount, currency), new IdempotencyKey(idempotencyKey), createdAt);
    }

    private static Money money(BigDecimal amount, String currency) {
        return Money.of(amount, Currency.getInstance(currency));
    }
}
