package io.github.emmanuelml78.walletapi.wallet.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable record of one balance change. {@code referenceId} points to the
 * deposit or transfer that caused it.
 */
public record LedgerEntry(
        UUID id,
        WalletId walletId,
        EntryType type,
        Money amount,
        Money balanceAfter,
        UUID referenceId,
        Instant createdAt) {

    static LedgerEntry record(WalletId walletId, EntryType type, Money amount, Money balanceAfter,
                              UUID referenceId, Instant at) {
        return new LedgerEntry(UUID.randomUUID(), walletId, type, amount, balanceAfter, referenceId, at);
    }
}
