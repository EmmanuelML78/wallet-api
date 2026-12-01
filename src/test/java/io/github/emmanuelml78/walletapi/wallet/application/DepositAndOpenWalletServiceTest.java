package io.github.emmanuelml78.walletapi.wallet.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositResult;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase.OpenWalletCommand;
import io.github.emmanuelml78.walletapi.wallet.application.service.DepositMoneyService;
import io.github.emmanuelml78.walletapi.wallet.application.service.OpenWalletService;
import io.github.emmanuelml78.walletapi.wallet.application.service.WalletQueryService;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKeyReusedException;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.MoneyDeposited;
import io.github.emmanuelml78.walletapi.wallet.domain.UnsupportedCurrencyException;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletAlreadyExistsException;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DepositAndOpenWalletServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

    private final InMemoryWalletAdapters store = new InMemoryWalletAdapters();
    private final OpenWalletService openWallet = new OpenWalletService(store.wallets, CLOCK);
    private final DepositMoneyService deposit = new DepositMoneyService(store.wallets, store.deposits, store.ledger, store.events, CLOCK);
    private final WalletQueryService queries = new WalletQueryService(store.wallets, store.ledger);

    private final UUID owner = UUID.randomUUID();

    @Test
    void opensAWalletInPesosByDefault() {
        Wallet wallet = openWallet.open(new OpenWalletCommand(owner, null));

        assertThat(wallet.balance()).isEqualTo(Money.of("0", "COP"));
        assertThat(queries.walletOf(owner).id()).isEqualTo(wallet.id());
    }

    @Test
    void aUserCanOnlyHaveOneWallet() {
        openWallet.open(new OpenWalletCommand(owner, "COP"));

        assertThatThrownBy(() -> openWallet.open(new OpenWalletCommand(owner, "USD")))
                .isInstanceOf(WalletAlreadyExistsException.class);
    }

    @Test
    void rejectsUnsupportedCurrencies() {
        assertThatThrownBy(() -> openWallet.open(new OpenWalletCommand(owner, "EUR")))
                .isInstanceOf(UnsupportedCurrencyException.class);
    }

    @Test
    void depositIncreasesBalanceAndIsIdempotent() {
        openWallet.open(new OpenWalletCommand(owner, null));

        DepositResult first = deposit.deposit(new DepositCommand(owner, new BigDecimal("50000"), "dep-1"));
        DepositResult retry = deposit.deposit(new DepositCommand(owner, new BigDecimal("50000"), "dep-1"));

        assertThat(first.replayed()).isFalse();
        assertThat(retry.replayed()).isTrue();
        assertThat(retry.deposit().id()).isEqualTo(first.deposit().id());
        assertThat(queries.walletOf(owner).balance()).isEqualTo(Money.of("50000", "COP"));
        assertThat(queries.ledgerOf(owner, 0, 10).entries()).hasSize(1);
        assertThat(store.events.all).as("a replay publishes nothing new").singleElement()
                .isInstanceOfSatisfying(MoneyDeposited.class, event -> {
                    assertThat(event.depositId()).isEqualTo(first.deposit().id());
                    assertThat(event.walletId()).isEqualTo(first.deposit().walletId());
                    assertThat(event.ownerId()).isEqualTo(owner);
                    assertThat(event.amount()).isEqualTo(Money.of("50000", "COP"));
                    assertThat(event.occurredAt()).isEqualTo(CLOCK.instant());
                });
    }

    @Test
    void depositKeyCannotBeReusedForAnotherAmount() {
        openWallet.open(new OpenWalletCommand(owner, null));
        deposit.deposit(new DepositCommand(owner, new BigDecimal("100"), "dep-1"));

        assertThatThrownBy(() -> deposit.deposit(new DepositCommand(owner, new BigDecimal("999"), "dep-1")))
                .isInstanceOf(IdempotencyKeyReusedException.class);
    }

    @Test
    void cannotDepositWithoutAWallet() {
        assertThatThrownBy(() -> deposit.deposit(new DepositCommand(owner, BigDecimal.TEN, "dep-1")))
                .isInstanceOf(WalletNotFoundException.class);
    }
}
