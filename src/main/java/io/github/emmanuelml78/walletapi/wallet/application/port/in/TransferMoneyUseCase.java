package io.github.emmanuelml78.walletapi.wallet.application.port.in;

import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import io.github.emmanuelml78.walletapi.wallet.domain.Transfer;
import java.math.BigDecimal;
import java.util.UUID;

public interface TransferMoneyUseCase {

    TransferResult transfer(TransferCommand command);

    /** The source wallet is always the caller's own wallet, resolved from {@code ownerId}. */
    record TransferCommand(UUID ownerId, UUID targetWalletId, BigDecimal amount, String idempotencyKey) {
    }

    /**
     * @param sourceBalance the source wallet balance right after the call
     * @param replayed      {@code true} when the idempotency key had already been processed
     */
    record TransferResult(Transfer transfer, Money sourceBalance, boolean replayed) {
    }
}
