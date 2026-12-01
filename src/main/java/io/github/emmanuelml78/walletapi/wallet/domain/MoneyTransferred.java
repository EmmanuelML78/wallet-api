package io.github.emmanuelml78.walletapi.wallet.domain;

import java.time.Instant;
import java.util.UUID;

/** Money moved from one wallet to another. The event belongs to the source wallet. */
public record MoneyTransferred(
        UUID eventId,
        UUID transferId,
        WalletId sourceWalletId,
        WalletId targetWalletId,
        Money amount,
        Instant occurredAt) implements WalletEvent {

    public static MoneyTransferred of(Transfer transfer) {
        return new MoneyTransferred(UUID.randomUUID(), transfer.id(), transfer.sourceWalletId(),
                transfer.targetWalletId(), transfer.amount(), transfer.createdAt());
    }

    @Override
    public WalletId walletId() {
        return sourceWalletId;
    }
}
