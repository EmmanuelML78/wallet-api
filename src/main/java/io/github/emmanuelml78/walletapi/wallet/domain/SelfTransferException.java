package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class SelfTransferException extends DomainException {

    public SelfTransferException() {
        super(Category.BUSINESS_RULE, "self_transfer", "A wallet cannot transfer money to itself");
    }
}
