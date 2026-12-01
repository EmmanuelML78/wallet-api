package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

/**
 * Persistence model for {@link Wallet}.
 *
 * <p>The {@code @Version} column lives only here: it is a persistence concern.
 * Hibernate adds {@code WHERE version = ?} to every UPDATE, so if another
 * transaction changed the row in the meantime the update matches zero rows and
 * fails instead of silently overwriting the other balance (a "lost update").
 */
@Entity
@Table(name = "wallets")
class WalletJpaEntity {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false, unique = true, updatable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WalletJpaEntity() {
        // for JPA
    }

    static WalletJpaEntity from(Wallet wallet) {
        WalletJpaEntity entity = new WalletJpaEntity();
        entity.id = wallet.id().value();
        entity.ownerId = wallet.ownerId();
        entity.currency = wallet.currency().getCurrencyCode();
        entity.balance = wallet.balance().amount();
        entity.createdAt = wallet.createdAt();
        return entity;
    }

    Wallet toDomain() {
        return Wallet.restore(new WalletId(id), ownerId, Money.of(balance, Currency.getInstance(currency)), createdAt);
    }

    void updateBalance(Money newBalance) {
        this.balance = newBalance.amount();
    }
}
