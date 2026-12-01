package io.github.emmanuelml78.walletapi.wallet.application.service;

import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.DepositRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletEventOutbox;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.Deposit;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKeyReusedException;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.MoneyDeposited;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletNotFoundException;
import java.time.Clock;
import java.util.Optional;

public class DepositMoneyService implements DepositMoneyUseCase {

    private final WalletRepository wallets;
    private final DepositRepository deposits;
    private final LedgerRepository ledger;
    private final WalletEventOutbox events;
    private final Clock clock;

    public DepositMoneyService(WalletRepository wallets, DepositRepository deposits, LedgerRepository ledger,
                               WalletEventOutbox events, Clock clock) {
        this.wallets = wallets;
        this.deposits = deposits;
        this.ledger = ledger;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public DepositResult deposit(DepositCommand command) {
        IdempotencyKey key = new IdempotencyKey(command.idempotencyKey());
        Wallet wallet = wallets.findByOwnerId(command.ownerId())
                .orElseThrow(() -> new WalletNotFoundException("The user has no wallet yet"));
        Money amount = wallet.money(command.amount());

        Optional<Deposit> previous = deposits.findByIdempotencyKey(wallet.id(), key);
        if (previous.isPresent()) {
            if (!previous.get().hasSamePayload(amount)) {
                throw new IdempotencyKeyReusedException();
            }
            return new DepositResult(previous.get(), wallet.balance(), true);
        }

        Deposit deposit = Deposit.request(wallet.id(), amount, key, clock.instant());
        var entry = wallet.deposit(deposit);
        wallets.save(wallet);
        deposits.add(deposit);
        ledger.append(entry);
        events.add(MoneyDeposited.of(deposit, wallet.ownerId()));
        return new DepositResult(deposit, wallet.balance(), false);
    }
}
