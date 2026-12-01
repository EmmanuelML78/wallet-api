package io.github.emmanuelml78.walletapi.wallet.infrastructure.config;

import io.github.emmanuelml78.walletapi.shared.infrastructure.persistence.TransactionalExecutor;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.WalletQueries;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.DepositRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.LedgerRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.TransferRepository;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletEventOutbox;
import io.github.emmanuelml78.walletapi.wallet.application.port.out.WalletRepository;
import io.github.emmanuelml78.walletapi.wallet.application.service.DepositMoneyService;
import io.github.emmanuelml78.walletapi.wallet.application.service.OpenWalletService;
import io.github.emmanuelml78.walletapi.wallet.application.service.TransferMoneyService;
import io.github.emmanuelml78.walletapi.wallet.application.service.WalletQueryService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composition root of the wallet feature.
 *
 * <p>Use cases are plain Java objects. Each write use case is wrapped in a lambda
 * that runs it through {@link TransactionalExecutor}: one transaction per call,
 * retried when it loses a race. This keeps {@code @Transactional} (and Spring)
 * out of the application layer.
 */
@Configuration(proxyBeanMethods = false)
class WalletConfiguration {

    @Bean
    OpenWalletUseCase openWalletUseCase(WalletRepository wallets, Clock clock, TransactionalExecutor transactions) {
        OpenWalletService service = new OpenWalletService(wallets, clock);
        return command -> transactions.execute(() -> service.open(command));
    }

    @Bean
    DepositMoneyUseCase depositMoneyUseCase(WalletRepository wallets, DepositRepository deposits,
                                            LedgerRepository ledger, WalletEventOutbox events, Clock clock,
                                            TransactionalExecutor transactions) {
        DepositMoneyService service = new DepositMoneyService(wallets, deposits, ledger, events, clock);
        return command -> transactions.execute(() -> service.deposit(command));
    }

    @Bean
    TransferMoneyUseCase transferMoneyUseCase(WalletRepository wallets, TransferRepository transfers,
                                              LedgerRepository ledger, WalletEventOutbox events, Clock clock,
                                              TransactionalExecutor transactions) {
        TransferMoneyService service = new TransferMoneyService(wallets, transfers, ledger, events, clock);
        return command -> transactions.execute(() -> service.transfer(command));
    }

    @Bean
    WalletQueries walletQueries(WalletRepository wallets, LedgerRepository ledger) {
        return new WalletQueryService(wallets, ledger);
    }
}
