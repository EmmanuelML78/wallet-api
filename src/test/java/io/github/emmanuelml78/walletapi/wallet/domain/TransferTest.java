package io.github.emmanuelml78.walletapi.wallet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TransferTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final IdempotencyKey KEY = new IdempotencyKey("key-1");

    @Test
    void cannotTransferToTheSameWallet() {
        WalletId wallet = WalletId.newId();

        assertThatThrownBy(() -> Transfer.request(wallet, wallet, Money.of("10", "COP"), KEY, NOW))
                .isInstanceOf(SelfTransferException.class);
    }

    @Test
    void cannotTransferZero() {
        assertThatThrownBy(() -> Transfer.request(WalletId.newId(), WalletId.newId(), Money.of("0", "COP"), KEY, NOW))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void acceptsAmountsUpToThePerCurrencyLimit() {
        Transfer transfer = Transfer.request(WalletId.newId(), WalletId.newId(), Money.of("10000000.00", "COP"), KEY, NOW);

        assertThat(transfer.amount()).isEqualTo(Money.of("10000000", "COP"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"COP:10000000.01", "USD:2500.01"})
    void rejectsAmountsAboveThePerCurrencyLimit(String input) {
        String[] parts = input.split(":");
        Money amount = Money.of(parts[1], parts[0]);

        assertThatThrownBy(() -> Transfer.request(WalletId.newId(), WalletId.newId(), amount, KEY, NOW))
                .isInstanceOf(TransferLimitExceededException.class);
    }
}
