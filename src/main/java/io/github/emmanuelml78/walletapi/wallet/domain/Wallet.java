package io.github.emmanuelml78.walletapi.wallet.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate root. Every balance change goes through this class, so the invariant
 * "the balance is never negative" is enforced in a single place, and every change
 * produces the {@link LedgerEntry} that explains it.
 */
public final class Wallet {

    private final WalletId id;
    private final UUID ownerId;
    private final Currency currency;
    private final Instant createdAt;
    private Money balance;

    private Wallet(WalletId id, UUID ownerId, Money balance, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        this.balance = Objects.requireNonNull(balance, "balance");
        this.currency = balance.currency();
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public static Wallet open(UUID ownerId, Currency currency, Instant now) {
        return new Wallet(WalletId.newId(), ownerId, Money.zero(currency), now);
    }

    /** Rebuilds a wallet from persistence; no business rules are re-applied. */
    public static Wallet restore(WalletId id, UUID ownerId, Money balance, Instant createdAt) {
        return new Wallet(id, ownerId, balance, createdAt);
    }

    public LedgerEntry deposit(Deposit deposit) {
        requireOwnOperation(deposit.walletId());
        balance = balance.plus(deposit.amount());
        return LedgerEntry.record(id, EntryType.DEPOSIT, deposit.amount(), balance, deposit.id(), deposit.createdAt());
    }

    public LedgerEntry debit(Transfer transfer) {
        requireOwnOperation(transfer.sourceWalletId());
        Money amount = transfer.amount();
        if (balance.isLessThan(amount)) {
            throw new InsufficientFundsException(id, balance, amount);
        }
        balance = balance.minus(amount);
        return LedgerEntry.record(id, EntryType.TRANSFER_OUT, amount, balance, transfer.id(), transfer.createdAt());
    }

    public LedgerEntry credit(Transfer transfer) {
        requireOwnOperation(transfer.targetWalletId());
        balance = balance.plus(transfer.amount());
        return LedgerEntry.record(id, EntryType.TRANSFER_IN, transfer.amount(), balance, transfer.id(), transfer.createdAt());
    }

    /** Expresses a raw amount in this wallet's currency. */
    public Money money(BigDecimal amount) {
        return Money.of(amount, currency);
    }

    private void requireOwnOperation(WalletId walletId) {
        if (!id.equals(walletId)) {
            throw new IllegalArgumentException("Operation targets wallet " + walletId + ", not " + id);
        }
    }

    public WalletId id() {
        return id;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public Currency currency() {
        return currency;
    }

    public Money balance() {
        return balance;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
