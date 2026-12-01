package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class InvalidAmountException extends DomainException {

    public InvalidAmountException(String message) {
        super(Category.INVALID_INPUT, "invalid_amount", message);
    }
}
