package io.github.emmanuelml78.walletapi.identity.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class WeakPasswordException extends DomainException {

    public WeakPasswordException(String message) {
        super(Category.INVALID_INPUT, "weak_password", message);
    }
}
