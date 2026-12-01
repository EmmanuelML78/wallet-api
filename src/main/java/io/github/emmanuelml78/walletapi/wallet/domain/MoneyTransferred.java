package io.github.emmanuelml78.walletapi.wallet.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Money moved from one wallet to another. The event belongs to the source wallet.
 * Both owners are included so consumers can show it to each user.
 */
public record MoneyTransferred(
        UUID eventId,
        UUID transferId,
        WalletId sourceWalletId,
        WalletId targetWalletId,
        UUID sourceOwnerId,
        UUID targetOwnerId,
        Money amount,
        Instant occurredAt) implements WalletEvent {

    public static MoneyTransferred of(Transfer transfer, UUID sourceOwnerId, UUID targetOwnerId) {
        return new MoneyTransferred(UUID.randomUUID(), transfer.id(), transfer.sourceWalletId(),
                transfer.targetWalletId(), sourceOwnerId, targetOwnerId, transfer.amount(), transfer.createdAt());
    }

    @Override
    public WalletId walletId() {
        return sourceWalletId;
    }
}
