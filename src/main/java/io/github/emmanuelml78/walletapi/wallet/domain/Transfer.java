package io.github.emmanuelml78.walletapi.wallet.domain;

import java.time.Instant;
import java.util.UUID;

/** A request to move money from one wallet to another. */
public record Transfer(
        UUID id,
        WalletId sourceWalletId,
        WalletId targetWalletId,
        Money amount,
        IdempotencyKey idempotencyKey,
        Instant createdAt) {

    public static Transfer request(WalletId source, WalletId target, Money amount, IdempotencyKey key, Instant now) {
        if (source.equals(target)) {
            throw new SelfTransferException();
        }
        if (amount.isZero()) {
            throw new InvalidAmountException("Transfer amount must be greater than zero");
        }
        Money limit = SupportedCurrencies.transferLimit(amount.currency());
        if (amount.isGreaterThan(limit)) {
            throw new TransferLimitExceededException(limit);
        }
        return new Transfer(UUID.randomUUID(), source, target, amount, key, now);
    }

    /** Whether a retried request with the same idempotency key asks for the same operation. */
    public boolean hasSamePayload(WalletId otherTarget, Money otherAmount) {
        return targetWalletId.equals(otherTarget) && amount.equals(otherAmount);
    }
}
