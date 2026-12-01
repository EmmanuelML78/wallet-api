package io.github.emmanuelml78.walletapi.wallet.domain;

import java.time.Instant;
import java.util.UUID;

/** Money was added to a wallet. {@code ownerId} lets consumers authorize reads by user. */
public record MoneyDeposited(UUID eventId, UUID depositId, WalletId walletId, UUID ownerId, Money amount,
                             Instant occurredAt)
        implements WalletEvent {

    public static MoneyDeposited of(Deposit deposit, UUID ownerId) {
        return new MoneyDeposited(UUID.randomUUID(), deposit.id(), deposit.walletId(), ownerId, deposit.amount(),
                deposit.createdAt());
    }
}
