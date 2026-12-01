package io.github.emmanuelml78.walletapi.wallet.application.port.in;

import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository.LedgerPage;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import java.util.UUID;

/** Read-only use cases. */
public interface WalletQueries {

    Wallet walletOf(UUID ownerId);

    LedgerPage ledgerOf(UUID ownerId, int page, int size);
}
