package io.github.emmanuelml78.walletapi.wallet.application.service;

import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.SupportedCurrencies;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletAlreadyExistsException;
import java.time.Clock;
import java.util.Currency;

public class OpenWalletService implements OpenWalletUseCase {

    private final WalletRepository wallets;
    private final Clock clock;

    public OpenWalletService(WalletRepository wallets, Clock clock) {
        this.wallets = wallets;
        this.clock = clock;
    }

    @Override
    public Wallet open(OpenWalletCommand command) {
        Currency currency = SupportedCurrencies.parse(command.currencyCode());
        // Fast path for a clear error. Two concurrent requests can both pass this
        // check; the unique constraint on owner_id then rejects the second one.
        if (wallets.findByOwnerId(command.ownerId()).isPresent()) {
            throw new WalletAlreadyExistsException();
        }
        Wallet wallet = Wallet.open(command.ownerId(), currency, clock.instant());
        wallets.save(wallet);
        return wallet;
    }
}
