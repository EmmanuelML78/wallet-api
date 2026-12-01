package io.github.emmanuelml78.walletapi.wallet.application.port.out;

import io.github.emmanuelml78.walletapi.wallet.domain.Deposit;
import io.github.emmanuelml78.walletapi.wallet.domain.IdempotencyKey;
import io.github.emmanuelml78.walletapi.wallet.domain.WalletId;
import java.util.Optional;

public interface DepositRepository {

    Optional<Deposit> findByIdempotencyKey(WalletId walletId, IdempotencyKey key);

    /** Must enforce uniqueness of (walletId, idempotencyKey). */
    void add(Deposit deposit);
}
