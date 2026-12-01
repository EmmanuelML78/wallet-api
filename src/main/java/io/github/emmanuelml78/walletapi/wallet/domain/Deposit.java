package io.github.emmanuelml78.walletapi.wallet.domain;

import java.time.Instant;
import java.util.UUID;

/** A top-up into a wallet (in production this would come from a payment provider). */
public record Deposit(UUID id, WalletId walletId, Money amount, IdempotencyKey idempotencyKey, Instant createdAt) {

    public static Deposit request(WalletId walletId, Money amount, IdempotencyKey key, Instant now) {
        if (amount.isZero()) {
            throw new InvalidAmountException("Deposit amount must be greater than zero");
        }
        return new Deposit(UUID.randomUUID(), walletId, amount, key, now);
    }

    /** Whether a retried request with the same idempotency key asks for the same operation. */
    public boolean hasSamePayload(Money otherAmount) {
        return amount.equals(otherAmount);
    }
}
