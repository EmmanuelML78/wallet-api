package io.github.emmanuelml78.walletapi.wallet.application.port.out;

import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.Transfer;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import java.util.Optional;

public interface TransferRepository {

    Optional<Transfer> findByIdempotencyKey(WalletId sourceWalletId, IdempotencyKey key);

    /** Must enforce uniqueness of (sourceWalletId, idempotencyKey). */
    void add(Transfer transfer);
}
