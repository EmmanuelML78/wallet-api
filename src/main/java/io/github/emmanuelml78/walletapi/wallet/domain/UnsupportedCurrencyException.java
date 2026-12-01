package io.github.emmanuelml78.walletapi.wallet.domain;

import io.github.emmanuelml78.walletapi.shared.domain.DomainException;
import java.util.Set;

public class UnsupportedCurrencyException extends DomainException {

    public UnsupportedCurrencyException(String code, Set<String> supported) {
        super(Category.INVALID_INPUT, "unsupported_currency", "Unsupported currency '" + code + "'. Supported: " + supported);
    }
}
