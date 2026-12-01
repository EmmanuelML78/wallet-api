package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.wallet.domain.Deposit;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

/** Persistence model for a deposit (append-only). */
@Entity
@Table(name = "deposits")
class DepositJpaEntity {

    @Id
    private UUID id;
    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected DepositJpaEntity() {
        // for JPA
    }

    static DepositJpaEntity from(Deposit deposit) {
        DepositJpaEntity entity = new DepositJpaEntity();
        entity.id = deposit.id();
        entity.walletId = deposit.walletId().value();
        entity.amount = deposit.amount().amount();
        entity.currency = deposit.amount().currency().getCurrencyCode();
        entity.idempotencyKey = deposit.idempotencyKey().value();
        entity.createdAt = deposit.createdAt();
        return entity;
    }

    Deposit toDomain() {
        return new Deposit(id, new WalletId(walletId), money(amount, currency),
                new IdempotencyKey(idempotencyKey), createdAt);
    }

    private static Money money(BigDecimal amount, String currency) {
        return Money.of(amount, Currency.getInstance(currency));
    }
}
