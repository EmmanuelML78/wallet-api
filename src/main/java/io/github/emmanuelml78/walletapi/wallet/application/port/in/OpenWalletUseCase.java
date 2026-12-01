package io.github.emmanuelml78.walletapi.wallet.application.port.in;

import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import java.util.UUID;

public interface OpenWalletUseCase {

    Wallet open(OpenWalletCommand command);

    /** @param currencyCode ISO 4217 code; {@code null} means the default currency. */
    record OpenWalletCommand(UUID ownerId, String currencyCode) {
    }
}
