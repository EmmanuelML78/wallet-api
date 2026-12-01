package io.github.emmanuelml78.walletapi.wallet.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase.TransferCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase.TransferResult;
import io.github.emmanuelml78.walletapi.wallet.application.service.TransferMoneyService;
import io.github.emmanuelml78.walletapi.wallet.domain.CurrencyMismatchException;
import io.github.emmanuelml78.walletapi.wallet.domain.EntryType;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKeyReusedException;
import io.github.emmanuelml78.walletapi.wallet.domain.InsufficientFundsException;
import io.github.emmanuelml78.walletapi.wallet.domain.LedgerEntry;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.MoneyTransferred;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransferMoneyServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final InMemoryWalletAdapters store = new InMemoryWalletAdapters();
    private final TransferMoneyService service = new TransferMoneyService(
            store.wallets, store.transfers, store.ledger, store.events, Clock.fixed(NOW, ZoneOffset.UTC));

    private Wallet alice;
    private Wallet bob;

    @BeforeEach
    void setUp() {
        alice = givenWallet("1000", "COP");
        bob = givenWallet("0", "COP");
    }

    @Test
    void movesMoneyAndWritesBothLedgerEntries() {
        TransferResult result = service.transfer(command(bob.id(), "250.50", "key-1"));

        assertThat(result.replayed()).isFalse();
        assertThat(result.sourceBalance()).isEqualTo(Money.of("749.50", "COP"));
        assertThat(store.wallets.get(alice.id()).balance()).isEqualTo(Money.of("749.50", "COP"));
        assertThat(store.wallets.get(bob.id()).balance()).isEqualTo(Money.of("250.50", "COP"));
        assertThat(store.transfers.all).hasSize(1);
        assertThat(store.ledger.all)
                .extracting(LedgerEntry::type, LedgerEntry::walletId)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(EntryType.TRANSFER_OUT, alice.id()),
                        org.assertj.core.groups.Tuple.tuple(EntryType.TRANSFER_IN, bob.id()));
    }

    @Test
    void recordsAMoneyTransferredEventForTheTransfer() {
        TransferResult result = service.transfer(command(bob.id(), "250.50", "key-1"));

        assertThat(store.events.all).singleElement().isInstanceOfSatisfying(MoneyTransferred.class, event -> {
            assertThat(event.transferId()).isEqualTo(result.transfer().id());
            assertThat(event.sourceWalletId()).isEqualTo(alice.id());
            assertThat(event.targetWalletId()).isEqualTo(bob.id());
            assertThat(event.sourceOwnerId()).isEqualTo(alice.ownerId());
            assertThat(event.targetOwnerId()).isEqualTo(bob.ownerId());
            assertThat(event.amount()).isEqualTo(Money.of("250.50", "COP"));
            assertThat(event.occurredAt()).isEqualTo(NOW);
            assertThat(event.eventId()).isNotNull();
        });
    }

    @Test
    void retryingWithTheSameKeyDoesNotMoveMoneyTwice() {
        TransferResult first = service.transfer(command(bob.id(), "100", "key-1"));
        TransferResult retry = service.transfer(command(bob.id(), "100", "key-1"));

        assertThat(retry.replayed()).isTrue();
        assertThat(retry.transfer().id()).isEqualTo(first.transfer().id());
        assertThat(store.wallets.get(alice.id()).balance()).isEqualTo(Money.of("900", "COP"));
        assertThat(store.transfers.all).hasSize(1);
        assertThat(store.ledger.all).hasSize(2);
        assertThat(store.events.all).as("a replay publishes nothing new").hasSize(1);
    }

    @Test
    void reusingAKeyForADifferentRequestIsRejected() {
        service.transfer(command(bob.id(), "100", "key-1"));

        assertThatThrownBy(() -> service.transfer(command(bob.id(), "200", "key-1")))
                .isInstanceOf(IdempotencyKeyReusedException.class);
    }

    @Test
    void insufficientFundsLeavesEverythingUntouched() {
        assertThatThrownBy(() -> service.transfer(command(bob.id(), "1000.01", "key-1")))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(store.wallets.get(alice.id()).balance()).isEqualTo(Money.of("1000", "COP"));
        assertThat(store.transfers.all).isEmpty();
        assertThat(store.ledger.all).isEmpty();
        assertThat(store.events.all).isEmpty();
    }

    @Test
    void failsWhenTheTargetWalletDoesNotExist() {
        assertThatThrownBy(() -> service.transfer(command(WalletId.newId(), "10", "key-1")))
                .isInstanceOf(WalletNotFoundException.class);
    }

    @Test
    void failsWhenTheCallerHasNoWallet() {
        TransferCommand command = new TransferCommand(UUID.randomUUID(), bob.id().value(), new BigDecimal("10"), "key-1");

        assertThatThrownBy(() -> service.transfer(command)).isInstanceOf(WalletNotFoundException.class);
    }

    @Test
    void cannotTransferBetweenWalletsInDifferentCurrencies() {
        Wallet dollars = givenWallet("0", "USD");

        assertThatThrownBy(() -> service.transfer(command(dollars.id(), "10", "key-1")))
                .isInstanceOf(CurrencyMismatchException.class);
        assertThat(store.wallets.get(alice.id()).balance()).isEqualTo(Money.of("1000", "COP"));
    }

    private TransferCommand command(WalletId target, String amount, String key) {
        return new TransferCommand(alice.ownerId(), target.value(), new BigDecimal(amount), key);
    }

    private Wallet givenWallet(String balance, String currency) {
        Wallet wallet = Wallet.restore(WalletId.newId(), UUID.randomUUID(), Money.of(balance, currency), NOW);
        store.wallets.save(wallet);
        return wallet;
    }
}
