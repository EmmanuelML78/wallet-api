package io.github.emmanuelml78.walletapi.wallet.application.port.in;

import io.github.emmanuelml78.walletapi.wallet.domain.Deposit;
import io.github.emmanuelml78.walletapi.wallet.domain.Money;
import java.math.BigDecimal;
import java.util.UUID;

public interface DepositMoneyUseCase {

    DepositResult deposit(DepositCommand command);

    record DepositCommand(UUID ownerId, BigDecimal amount, String idempotencyKey) {
    }

    /**
     * @param walletBalance the wallet balance right after the call
     * @param replayed      {@code true} when the idempotency key had already been processed
     */
    record DepositResult(Deposit deposit, Money walletBalance, boolean replayed) {
    }
}
