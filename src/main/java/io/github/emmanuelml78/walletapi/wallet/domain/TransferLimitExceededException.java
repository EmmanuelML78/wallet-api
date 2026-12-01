package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class TransferLimitExceededException extends DomainException {

    public TransferLimitExceededException(Money limit) {
        super(Category.BUSINESS_RULE, "transfer_limit_exceeded", "A single transfer cannot exceed " + limit);
    }
}
