package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class InvalidIdempotencyKeyException extends DomainException {

    public InvalidIdempotencyKeyException() {
        super(Category.INVALID_INPUT, "invalid_idempotency_key", "Idempotency-Key header must be 1-64 characters: letters, digits, '-' or '_'");
    }
}
