package io.github.emmanuelml78.walletapi.wallet.application.port.out;

import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import java.util.Optional;
import java.util.UUID;

public interface WalletRepository {

    Optional<Wallet> findById(WalletId id);

    Optional<Wallet> findByOwnerId(UUID ownerId);

    /**
     * Inserts a new wallet or updates the balance of an existing one.
     * Implementations must reject the update if the wallet changed since it was
     * loaded in the current unit of work (optimistic locking).
     */
    void save(Wallet wallet);
}
