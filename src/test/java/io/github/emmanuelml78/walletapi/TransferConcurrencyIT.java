package io.github.emmanuelml78.walletapi;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import io.github.emmanuelml78.walletapi.shared.infrastructure.persistence.ConcurrentUpdateException;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase.OpenWalletCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase.TransferCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase.TransferResult;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.WalletQueries;
import io.github.emmanuelml78.walletapi.wallet.domain.InsufficientFundsException;
import io.github.emmanuelml78.walletapi.wallet.domain.Wallet;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Fires many transfers at the same time against a real PostgreSQL and checks that
 * no money is created or lost and no balance goes negative.
 */
class TransferConcurrencyIT extends IntegrationTest {

    private static final int REQUESTS = 20;

    @Autowired RegisterUserUseCase registerUser;
    @Autowired OpenWalletUseCase openWallet;
    @Autowired DepositMoneyUseCase depositMoney;
    @Autowired TransferMoneyUseCase transferMoney;
    @Autowired WalletQueries queries;
    @Autowired JdbcTemplate jdbc;

    @Test
    void concurrentTransfersNeverOverdrawTheWallet() throws Exception {
        UUID alice = userWithWallet("500");
        UUID bob = userWithWallet("0");
        UUID bobWallet = queries.walletOf(bob).id().value();

        List<Outcome> outcomes = runConcurrently(i ->
                transferMoney.transfer(new TransferCommand(alice, bobWallet, new BigDecimal("100"), "key-" + i)));

        long succeeded = outcomes.stream().filter(o -> o == Outcome.SUCCESS).count();
        assertThat(succeeded).as("at most 500 / 100 transfers can succeed").isBetween(1L, 5L);
        assertThat(outcomes).doesNotContain(Outcome.UNEXPECTED_ERROR);

        BigDecimal moved = BigDecimal.valueOf(100L * succeeded);
        assertThat(balanceOf(alice)).isEqualByComparingTo(new BigDecimal("500").subtract(moved));
        assertThat(balanceOf(bob)).isEqualByComparingTo(moved);
        assertThat(countTransfersFrom(alice)).isEqualTo(succeeded);
        assertThat(countOutboxEvents("MoneyTransferred", alice)).isEqualTo(succeeded);
    }

    @Test
    void concurrentRetriesWithTheSameKeyMoveMoneyOnce() throws Exception {
        UUID alice = userWithWallet("1000");
        UUID bob = userWithWallet("0");
        UUID bobWallet = queries.walletOf(bob).id().value();

        List<Outcome> outcomes = runConcurrently(i ->
                transferMoney.transfer(new TransferCommand(alice, bobWallet, new BigDecimal("250"), "same-key")));

        assertThat(outcomes).doesNotContain(Outcome.UNEXPECTED_ERROR, Outcome.INSUFFICIENT_FUNDS);
        assertThat(balanceOf(alice)).isEqualByComparingTo("750");
        assertThat(balanceOf(bob)).isEqualByComparingTo("250");
        assertThat(countTransfersFrom(alice)).isEqualTo(1);
        assertThat(countOutboxEvents("MoneyTransferred", alice)).as("one transfer, one event").isEqualTo(1);
    }

    // --- helpers -----------------------------------------------------------------------------

    private enum Outcome { SUCCESS, INSUFFICIENT_FUNDS, CONCURRENT_UPDATE, UNEXPECTED_ERROR }

    private interface Attempt {
        TransferResult run(int index);
    }

    private List<Outcome> runConcurrently(Attempt attempt) throws InterruptedException {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Outcome>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(REQUESTS)) {
            for (int i = 0; i < REQUESTS; i++) {
                int index = i;
                Callable<Outcome> task = () -> {
                    start.await();
                    attempt.run(index);
                    return Outcome.SUCCESS;
                };
                futures.add(pool.submit(task));
            }
            start.countDown();
        }
        List<Outcome> outcomes = new ArrayList<>();
        for (Future<Outcome> future : futures) {
            outcomes.add(outcomeOf(future));
        }
        return outcomes;
    }

    private static Outcome outcomeOf(Future<Outcome> future) throws InterruptedException {
        try {
            return future.get();
        } catch (ExecutionException e) {
            return switch (e.getCause()) {
                case InsufficientFundsException ignored -> Outcome.INSUFFICIENT_FUNDS;
                case ConcurrentUpdateException ignored -> Outcome.CONCURRENT_UPDATE;
                default -> {
                    e.getCause().printStackTrace();
                    yield Outcome.UNEXPECTED_ERROR;
                }
            };
        }
    }

    private UUID userWithWallet(String initialBalance) {
        UUID userId = registerUser.register(
                new RegisterUserCommand("user-" + UUID.randomUUID() + "@example.com", "s3cretpass")).id();
        Wallet wallet = openWallet.open(new OpenWalletCommand(userId, "COP"));
        BigDecimal amount = new BigDecimal(initialBalance);
        if (amount.signum() > 0) {
            depositMoney.deposit(new DepositCommand(userId, amount, "initial"));
        }
        assertThat(wallet.balance().isZero()).isTrue();
        return userId;
    }

    private BigDecimal balanceOf(UUID owner) {
        return queries.walletOf(owner).balance().amount();
    }

    private long countTransfersFrom(UUID owner) {
        UUID walletId = queries.walletOf(owner).id().value();
        Long count = jdbc.queryForObject("SELECT count(*) FROM transfers WHERE source_wallet_id = ?", Long.class, walletId);
        return count == null ? 0 : count;
    }

    private long countOutboxEvents(String eventType, UUID owner) {
        UUID walletId = queries.walletOf(owner).id().value();
        Long count = jdbc.queryForObject(
                "SELECT count(*) FROM outbox_events WHERE event_type = ? AND aggregate_id = ?",
                Long.class, eventType, walletId);
        return count == null ? 0 : count;
    }
}
