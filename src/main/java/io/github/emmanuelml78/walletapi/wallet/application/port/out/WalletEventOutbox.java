package io.github.emmanuelml78.walletapi.wallet.application.port.out;

import io.github.emmanuelml78.walletapi.wallet.domain.WalletEvent;

/**
 * Records events to be published later (transactional outbox).
 *
 * <p>Implementations must store the event in the same transaction as the state
 * change that produced it, so either both are committed or neither is. Publishing
 * to a broker happens afterwards, outside the use case.
 */
public interface WalletEventOutbox {

    void add(WalletEvent event);
}
