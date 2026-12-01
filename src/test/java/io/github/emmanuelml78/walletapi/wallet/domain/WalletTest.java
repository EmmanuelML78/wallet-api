package io.github.emmanuelml78.walletapi.wallet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WalletTest {

    private static final Currency COP = Currency.getInstance("COP");
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void opensWithZeroBalance() {
        Wallet wallet = Wallet.open(UUID.randomUUID(), COP, NOW);

        assertThat(wallet.balance()).isEqualTo(Money.zero(COP));
    }

    @Test
    void depositIncreasesBalanceAndRecordsLedgerEntry() {
        Wallet wallet = Wallet.open(UUID.randomUUID(), COP, NOW);
        Deposit deposit = Deposit.request(wallet.id(), Money.of("1000", "COP"), new IdempotencyKey("d-1"), NOW);

        LedgerEntry entry = wallet.deposit(deposit);

        assertThat(wallet.balance()).isEqualTo(Money.of("1000", "COP"));
        assertThat(entry.type()).isEqualTo(EntryType.DEPOSIT);
        assertThat(entry.balanceAfter()).isEqualTo(Money.of("1000", "COP"));
        assertThat(entry.referenceId()).isEqualTo(deposit.id());
    }

    @Test
    void transferMovesMoneyBetweenWallets() {
        Wallet source = walletWith("500");
        Wallet target = walletWith("0");
        Transfer transfer = Transfer.request(source.id(), target.id(), Money.of("200", "COP"), new IdempotencyKey("t-1"), NOW);

        LedgerEntry debit = source.debit(transfer);
        LedgerEntry credit = target.credit(transfer);

        assertThat(source.balance()).isEqualTo(Money.of("300", "COP"));
        assertThat(target.balance()).isEqualTo(Money.of("200", "COP"));
        assertThat(debit.type()).isEqualTo(EntryType.TRANSFER_OUT);
        assertThat(credit.type()).isEqualTo(EntryType.TRANSFER_IN);
    }

    @Test
    void cannotDebitMoreThanTheBalance() {
        Wallet source = walletWith("100");
        Transfer transfer = Transfer.request(source.id(), WalletId.newId(), Money.of("100.01", "COP"), new IdempotencyKey("t-1"), NOW);

        assertThatThrownBy(() -> source.debit(transfer)).isInstanceOf(InsufficientFundsException.class);
        assertThat(source.balance()).isEqualTo(Money.of("100", "COP"));
    }

    @Test
    void canSpendTheExactBalance() {
        Wallet source = walletWith("100");
        Transfer transfer = Transfer.request(source.id(), WalletId.newId(), Money.of("100", "COP"), new IdempotencyKey("t-1"), NOW);

        source.debit(transfer);

        assertThat(source.balance().isZero()).isTrue();
    }

    @Test
    void cannotReceiveMoneyInAnotherCurrency() {
        Wallet copWallet = walletWith("100");
        Wallet usdWallet = Wallet.open(UUID.randomUUID(), Currency.getInstance("USD"), NOW);
        Transfer transfer = Transfer.request(copWallet.id(), usdWallet.id(), Money.of("10", "COP"), new IdempotencyKey("t-1"), NOW);

        assertThatThrownBy(() -> usdWallet.credit(transfer)).isInstanceOf(CurrencyMismatchException.class);
    }

    private static Wallet walletWith(String balance) {
        return Wallet.restore(WalletId.newId(), UUID.randomUUID(), Money.of(balance, "COP"), NOW);
    }
}
