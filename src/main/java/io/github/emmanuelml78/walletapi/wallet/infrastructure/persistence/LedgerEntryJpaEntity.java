package io.github.emmanuelml78.walletapi.wallet.infrastructure.persistence;

import io.github.emmanuelml78.walletapi.wallet.domain.EntryType;
import io.github.emmanuelml78.walletapi.wallet.domain.LedgerEntry;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

/** Persistence model for a ledger entry (append-only). */
@Entity
@Table(name = "ledger_entries")
class LedgerEntryJpaEntity {

    @Id
    private UUID id;
    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EntryType type;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(name = "reference_id", nullable = false)
    private UUID referenceId;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LedgerEntryJpaEntity() {
        // for JPA
    }

    static LedgerEntryJpaEntity from(LedgerEntry entry) {
        LedgerEntryJpaEntity entity = new LedgerEntryJpaEntity();
        entity.id = entry.id();
        entity.walletId = entry.walletId().value();
        entity.type = entry.type();
        entity.amount = entry.amount().amount();
        entity.balanceAfter = entry.balanceAfter().amount();
        entity.currency = entry.amount().currency().getCurrencyCode();
        entity.referenceId = entry.referenceId();
        entity.createdAt = entry.createdAt();
        return entity;
    }

    LedgerEntry toDomain() {
        return new LedgerEntry(id, new WalletId(walletId), type, money(amount, currency),
                money(balanceAfter, currency), referenceId, createdAt);
    }

    private static Money money(BigDecimal amount, String currency) {
        return Money.of(amount, Currency.getInstance(currency));
    }
}
