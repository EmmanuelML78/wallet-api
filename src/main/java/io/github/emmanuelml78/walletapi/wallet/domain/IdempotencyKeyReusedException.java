package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class IdempotencyKeyReusedException extends DomainException {

    public IdempotencyKeyReusedException() {
        super(Category.CONFLICT, "idempotency_key_reused", "This Idempotency-Key was already used with a different request payload");
    }
}
