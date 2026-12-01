package io.github.emmanuelml78.walletapi.shared.infrastructure.persistence;

import java.sql.SQLException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs a use case inside one database transaction and retries it when it lost a
 * race against a concurrent request.
 *
 * <p>Two kinds of failure are retried, because a fresh attempt sees the winner's
 * committed data and can then succeed or fail with a proper business error:
 * <ul>
 *   <li>optimistic locking / deadlock failures ({@link ConcurrencyFailureException}),</li>
 *   <li>unique-constraint violations (SQLState 23505), e.g. two requests racing with
 *       the same idempotency key: the retry finds the first one and replays it.</li>
 * </ul>
 * Any other error is propagated untouched.
 */
public class TransactionalExecutor {

    private static final Logger log = LoggerFactory.getLogger(TransactionalExecutor.class);
    private static final String UNIQUE_VIOLATION = "23505";

    private final TransactionTemplate transactionTemplate;
    private final int maxAttempts;

    public TransactionalExecutor(PlatformTransactionManager transactionManager, int maxAttempts) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1");
        }
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.maxAttempts = maxAttempts;
    }

    public <T> T execute(Supplier<T> work) {
        for (int attempt = 1; ; attempt++) {
            try {
                return transactionTemplate.execute(status -> work.get());
            } catch (ConcurrencyFailureException | DataIntegrityViolationException e) {
                if (e instanceof DataIntegrityViolationException && !isUniqueViolation(e)) {
                    throw e;
                }
                if (attempt >= maxAttempts) {
                    throw new ConcurrentUpdateException(e);
                }
                log.debug("Concurrent modification detected (attempt {}/{}), retrying", attempt, maxAttempts);
                backOff(attempt);
            }
        }
    }

    static boolean isUniqueViolation(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    /** Small randomized pause so competing requests do not collide again in lockstep. */
    private static void backOff(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(5, 20) * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retrying", e);
        }
    }
}
