package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class WalletNotFoundException extends DomainException {

    public WalletNotFoundException(String message) {
        super(Category.NOT_FOUND, "wallet_not_found", message);
    }
}
