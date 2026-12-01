package io.github.emmanuelml78.walletapi.identity.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class InvalidCredentialsException extends DomainException {

    public InvalidCredentialsException() {
        super(Category.UNAUTHENTICATED, "invalid_credentials", "Email or password is incorrect");
    }
}
