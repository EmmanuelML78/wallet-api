package io.github.emmanuelml78.walletapi.wallet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void normalizesToTwoDecimals() {
        assertThat(Money.of("10", "COP").amount()).isEqualTo(new BigDecimal("10.00"));
        assertThat(Money.of("10", "COP")).isEqualTo(Money.of("10.0", "COP"));
    }

    @Test
    void rejectsNegativeAmounts() {
        assertThatThrownBy(() -> Money.of("-1", "COP"))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void rejectsMoreThanTwoDecimalsInsteadOfRounding() {
        assertThatThrownBy(() -> Money.of("10.005", "COP"))
                .isInstanceOf(InvalidAmountException.class)
                .hasMessageContaining("2 decimal places");
    }

    @Test
    void addsAndSubtracts() {
        Money ten = Money.of("10.50", "COP");
        Money three = Money.of("3.25", "COP");

        assertThat(ten.plus(three)).isEqualTo(Money.of("13.75", "COP"));
        assertThat(ten.minus(three)).isEqualTo(Money.of("7.25", "COP"));
    }

    @Test
    void refusesToMixCurrencies() {
        assertThatThrownBy(() -> Money.of("1", "COP").plus(Money.of("1", "USD")))
                .isInstanceOf(CurrencyMismatchException.class);
    }
}
