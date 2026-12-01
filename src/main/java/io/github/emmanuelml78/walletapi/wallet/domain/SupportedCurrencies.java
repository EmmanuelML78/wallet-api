package io.github.emmanuelml78.walletapi.wallet.domain;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Map;
import java.util.Set;

/** Currencies a wallet can hold, and the maximum amount of a single transfer in each. */
public final class SupportedCurrencies {

    public static final Currency DEFAULT = Currency.getInstance("COP");

    private static final Map<Currency, BigDecimal> TRANSFER_LIMITS = Map.of(
            Currency.getInstance("COP"), new BigDecimal("10000000.00"),
            Currency.getInstance("USD"), new BigDecimal("2500.00"));

    private SupportedCurrencies() {
    }

    /** Parses a currency code; {@code null} or blank means the default currency (COP). */
    public static Currency parse(String code) {
        if (code == null || code.isBlank()) {
            return DEFAULT;
        }
        Currency currency;
        try {
            currency = Currency.getInstance(code.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new UnsupportedCurrencyException(code, codes());
        }
        if (!TRANSFER_LIMITS.containsKey(currency)) {
            throw new UnsupportedCurrencyException(code, codes());
        }
        return currency;
    }

    public static Money transferLimit(Currency currency) {
        BigDecimal limit = TRANSFER_LIMITS.get(currency);
        if (limit == null) {
            throw new UnsupportedCurrencyException(currency.getCurrencyCode(), codes());
        }
        return Money.of(limit, currency);
    }

    private static Set<String> codes() {
        return Set.of("COP", "USD");
    }
}
