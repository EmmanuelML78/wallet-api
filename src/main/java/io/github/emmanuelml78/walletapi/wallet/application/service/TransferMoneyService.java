package io.github.emmanuelml78.walletapi.wallet.application.service;

import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.TransferRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletEventOutbox;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKeyReusedException;
import io.github.emmanuelml78.walletapi.wallet.domain.LedgerEntry;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.MoneyTransferred;
import io.github.emmanuelml78.walletapi.wallet.domain.Transfer;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletNotFoundException;
import java.time.Clock;
import java.util.Optional;

/**
 * Moves money between two wallets.
 *
 * <p>This class is plain Java: it does not open transactions or retry. Both
 * concerns are infrastructure and are added by a decorator when the use case is
 * wired (see {@code WalletConfiguration}). The service only has to guarantee that
 * all changes happen through the ports, so they commit or roll back together.
 */
public class TransferMoneyService implements TransferMoneyUseCase {

    private final WalletRepository wallets;
    private final TransferRepository transfers;
    private final LedgerRepository ledger;
    private final WalletEventOutbox events;
    private final Clock clock;

    public TransferMoneyService(WalletRepository wallets, TransferRepository transfers, LedgerRepository ledger,
                                WalletEventOutbox events, Clock clock) {
        this.wallets = wallets;
        this.transfers = transfers;
        this.ledger = ledger;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public TransferResult transfer(TransferCommand command) {
        IdempotencyKey key = new IdempotencyKey(command.idempotencyKey());
        Wallet source = wallets.findByOwnerId(command.ownerId())
                .orElseThrow(() -> new WalletNotFoundException("The user has no wallet yet"));
        WalletId targetId = new WalletId(command.targetWalletId());
        Money amount = source.money(command.amount());

        Optional<Transfer> previous = transfers.findByIdempotencyKey(source.id(), key);
        if (previous.isPresent()) {
            if (!previous.get().hasSamePayload(targetId, amount)) {
                throw new IdempotencyKeyReusedException();
            }
            return new TransferResult(previous.get(), source.balance(), true);
        }

        Transfer transfer = Transfer.request(source.id(), targetId, amount, key, clock.instant());
        Wallet target = wallets.findById(targetId)
                .orElseThrow(() -> new WalletNotFoundException("Target wallet " + targetId + " does not exist"));

        LedgerEntry debit = source.debit(transfer);
        LedgerEntry credit = target.credit(transfer);

        wallets.save(source);
        wallets.save(target);
        transfers.add(transfer);
        ledger.append(debit);
        ledger.append(credit);
        events.add(MoneyTransferred.of(transfer, source.ownerId(), target.ownerId()));
        return new TransferResult(transfer, source.balance(), false);
    }
}
