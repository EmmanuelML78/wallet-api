package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;
import java.util.Currency;

public class CurrencyMismatchException extends DomainException {

    public CurrencyMismatchException(Currency expected, Currency actual) {
        super(Category.BUSINESS_RULE, "currency_mismatch", "Currency mismatch: expected " + expected + " but got " + actual);
    }
}
