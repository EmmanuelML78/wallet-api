package io.github.emmanuelml78.walletapi.wallet.application.service;

import io.github.emmanuelml78.walletapi.wallet.application.port.in.WalletQueries;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository.LedgerPage;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletRepository;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletNotFoundException;
import java.util.UUID;

public class WalletQueryService implements WalletQueries {

    private final WalletRepository wallets;
    private final LedgerRepository ledger;

    public WalletQueryService(WalletRepository wallets, LedgerRepository ledger) {
        this.wallets = wallets;
        this.ledger = ledger;
    }

    @Override
    public Wallet walletOf(UUID ownerId) {
        return wallets.findByOwnerId(ownerId)
                .orElseThrow(() -> new WalletNotFoundException("The user has no wallet yet"));
    }

    @Override
    public LedgerPage ledgerOf(UUID ownerId, int page, int size) {
        return ledger.findByWallet(walletOf(ownerId).id(), page, size);
    }
}
