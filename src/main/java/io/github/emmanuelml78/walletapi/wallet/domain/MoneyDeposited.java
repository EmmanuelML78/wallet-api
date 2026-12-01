package io.github.emmanuelml78.walletapi.wallet.domain;

import java.time.Instant;
import java.util.UUID;

/** Money was added to a wallet. */
public record MoneyDeposited(UUID eventId, UUID depositId, WalletId walletId, Money amount, Instant occurredAt)
        implements WalletEvent {

    public static MoneyDeposited of(Deposit deposit) {
        return new MoneyDeposited(UUID.randomUUID(), deposit.id(), deposit.walletId(), deposit.amount(),
                deposit.createdAt());
    }
}
