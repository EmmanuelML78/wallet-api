package io.github.emmanuelml78.walletapi.identity.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class EmailAlreadyRegisteredException extends DomainException {

    public EmailAlreadyRegisteredException() {
        super(Category.CONFLICT, "email_already_registered", "An account with this email already exists");
    }
}
