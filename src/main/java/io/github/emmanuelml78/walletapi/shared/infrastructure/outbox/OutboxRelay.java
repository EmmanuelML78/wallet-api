package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Publishes pending outbox events and marks them as published.
 *
 * <p>Each batch runs in one transaction: lock pending rows, publish them, stamp
 * the accepted ones. If the process dies after publishing but before the commit,
 * the rows stay pending and are published again, so delivery is at-least-once
 * and consumers deduplicate by {@code eventId}.
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    /** Upper bound per run, so one run cannot hog the scheduler thread forever. */
    private static final int MAX_BATCHES_PER_RUN = 20;

    private final OutboxEventJpaRepository repository;
    private final TransactionTemplate transactions;
    private final OutboxPublisher publisher;
    private final Clock clock;
    private final int batchSize;

    OutboxRelay(OutboxEventJpaRepository repository, TransactionTemplate transactions,
                OutboxPublisher publisher, Clock clock, int batchSize) {
        this.repository = repository;
        this.transactions = transactions;
        this.publisher = publisher;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${wallet.outbox.relay.interval:1s}")
    void relayOnSchedule() {
        try {
            relayPending();
        } catch (RuntimeException e) {
            log.warn("Outbox relay run failed; pending events will be retried: {}", e.getMessage());
        }
    }

    /**
     * Publishes batches until the outbox is drained, a batch is not fully accepted,
     * or the per-run limit is reached.
     *
     * @return how many events were published
     */
    public int relayPending() {
        int published = 0;
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            Integer accepted = transactions.execute(status -> relayBatch());
            int count = accepted == null ? 0 : accepted;
            published += count;
            if (count < batchSize) {
                break;
            }
        }
        return published;
    }

    private int relayBatch() {
        List<OutboxEventJpaEntity> pending = repository.lockPending(batchSize);
        if (pending.isEmpty()) {
            return 0;
        }
        Set<UUID> accepted = publisher.publish(pending.stream().map(OutboxEventJpaEntity::toMessage).toList());
        Instant now = clock.instant();
        pending.stream().filter(event -> accepted.contains(event.id())).forEach(event -> event.markPublished(now));
        if (accepted.size() < pending.size()) {
            log.warn("Broker rejected {} of {} outbox events; they stay pending", pending.size() - accepted.size(),
                    pending.size());
        }
        return accepted.size();
    }
}
