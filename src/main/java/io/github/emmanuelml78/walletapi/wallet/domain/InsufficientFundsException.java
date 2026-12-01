package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;

public class InsufficientFundsException extends DomainException {

    public InsufficientFundsException(WalletId walletId, Money balance, Money requested) {
        super(Category.BUSINESS_RULE, "insufficient_funds", "Wallet " + walletId + " has " + balance + " but " + requested + " was requested");
    }
}
