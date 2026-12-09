package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;

/**
 * How far behind the outbox is. A few pending events are normal between relay
 * runs; an oldest pending event that keeps getting older means the relay is
 * stuck or the broker keeps rejecting an event, which is what to alert on.
 *
 * <p>Both values are read from the database when metrics are scraped, so they
 * are correct across replicas and also while the relay is turned off.
 */
@Component
class OutboxMetrics implements MeterBinder {

    private final OutboxEventJpaRepository repository;
    private final Clock clock;

    OutboxMetrics(OutboxEventJpaRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("wallet.outbox.pending", repository, OutboxEventJpaRepository::countByPublishedAtIsNull)
                .description("Outbox events not yet published")
                .register(registry);
        Gauge.builder("wallet.outbox.oldest.pending.age", this, OutboxMetrics::oldestPendingAgeSeconds)
                .description("Age of the oldest unpublished outbox event; 0 when none is pending")
                .baseUnit("seconds")
                .register(registry);
    }

    private double oldestPendingAgeSeconds() {
        Instant oldest = repository.oldestPendingOccurredAt();
        return oldest == null ? 0 : Duration.between(oldest, clock.instant()).toMillis() / 1000.0;
    }
}
