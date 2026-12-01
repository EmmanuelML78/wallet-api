package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.emmanuelml78.walletapi.IntegrationTest;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs the relay against a real PostgreSQL with in-test publishers, so locking
 * and bookkeeping are checked without any broker.
 */
class OutboxRelayIT extends IntegrationTest {

    @Autowired OutboxEventJpaRepository repository;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired JdbcTemplate jdbc;

    @Test
    void twoRelaysRunningAtTheSameTimePublishEachEventOnce() throws Exception {
        UUID aggregate = UUID.randomUUID();
        List<UUID> ids = givenPendingEvents(aggregate, 40);
        List<UUID> sent = Collections.synchronizedList(new ArrayList<>());
        OutboxPublisher slowPublisher = messages -> {
            sleep(20);
            messages.forEach(message -> sent.add(message.id()));
            return idsOf(messages);
        };

        CountDownLatch start = new CountDownLatch(1);
        Callable<Integer> run = () -> {
            start.await();
            return drain(relay(slowPublisher));
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> runs = List.of(pool.submit(run), pool.submit(run));
            start.countDown();
            for (Future<Integer> future : runs) {
                future.get();
            }
        }

        assertThat(sent.stream().filter(ids::contains).toList()).as("each event sent exactly once")
                .containsExactlyInAnyOrderElementsOf(ids);
        assertThat(pendingIds(aggregate)).isEmpty();
    }

    @Test
    void anEventTheBrokerRejectsStaysPendingForTheNextRun() {
        UUID aggregate = UUID.randomUUID();
        List<UUID> ids = givenPendingEvents(aggregate, 3);
        UUID rejected = ids.get(1);
        OutboxPublisher partialPublisher = messages -> {
            Set<UUID> published = idsOf(messages);
            published.remove(rejected);
            return published;
        };

        drain(relay(partialPublisher));

        assertThat(pendingIds(aggregate)).containsExactly(rejected);

        drain(relay(OutboxRelayIT::idsOf));

        assertThat(pendingIds(aggregate)).isEmpty();
    }

    @Test
    void aBrokerFailureMarksNothingAsPublished() {
        UUID aggregate = UUID.randomUUID();
        givenPendingEvents(aggregate, 3);
        OutboxPublisher brokenPublisher = messages -> {
            throw new IllegalStateException("broker unreachable");
        };

        assertThatThrownBy(() -> relay(brokenPublisher).relayPending()).hasMessageContaining("broker unreachable");

        assertThat(pendingIds(aggregate)).hasSize(3);
    }

    @Test
    void publishedEventsAreNotSentAgain() {
        UUID aggregate = UUID.randomUUID();
        List<UUID> ids = givenPendingEvents(aggregate, 2);
        drain(relay(OutboxRelayIT::idsOf));
        List<UUID> sentLater = new ArrayList<>();

        drain(relay(messages -> {
            messages.forEach(message -> sentLater.add(message.id()));
            return idsOf(messages);
        }));

        assertThat(sentLater).doesNotContainAnyElementsOf(ids);
    }

    // --- helpers -----------------------------------------------------------------------------

    private OutboxRelay relay(OutboxPublisher publisher) {
        return new OutboxRelay(repository, new TransactionTemplate(transactionManager), publisher,
                Clock.systemUTC(), 5);
    }

    /**
     * Runs the relay until it publishes nothing more. Other integration tests share
     * this database and leave older pending events, so one run may not reach ours.
     */
    private static int drain(OutboxRelay relay) {
        int total = 0;
        int published;
        do {
            published = relay.relayPending();
            total += published;
        } while (published > 0);
        return total;
    }

    private static Set<UUID> idsOf(List<OutboxMessage> messages) {
        Set<UUID> ids = new HashSet<>();
        messages.forEach(message -> ids.add(message.id()));
        return ids;
    }

    private List<UUID> givenPendingEvents(UUID aggregate, int count) {
        List<UUID> ids = new ArrayList<>();
        Instant base = Instant.now();
        for (int i = 0; i < count; i++) {
            UUID id = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, payload, occurred_at)
                    VALUES (?, 'test', ?, 'TestEvent', CAST(? AS jsonb), ?)""",
                    id, aggregate, "{\"n\":" + i + "}", Timestamp.from(base.plusMillis(i)));
            ids.add(id);
        }
        return ids;
    }

    private List<UUID> pendingIds(UUID aggregate) {
        return jdbc.queryForList("SELECT id FROM outbox_events WHERE aggregate_id = ? AND published_at IS NULL",
                UUID.class, aggregate);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
