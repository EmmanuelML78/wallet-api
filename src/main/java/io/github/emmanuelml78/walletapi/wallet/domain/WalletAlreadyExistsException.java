package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class WalletAlreadyExistsException extends DomainException {

    public WalletAlreadyExistsException() {
        super(Category.CONFLICT, "wallet_already_exists", "The user already has a wallet");
    }
}
