package io.github.emmanuelml78.walletapi.identity.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class InvalidEmailException extends DomainException {

    public InvalidEmailException() {
        super(Category.INVALID_INPUT, "invalid_email", "Email address is not valid");
    }
}
