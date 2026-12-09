package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface OutboxEventJpaRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {

    /**
     * Locks the oldest pending events. {@code SKIP LOCKED} lets several relays (one
     * per application replica) work in parallel: rows another relay already holds
     * are skipped instead of waited for, so no event is sent twice by two relays.
     */
    @Query(value = """
            SELECT * FROM outbox_events
            WHERE published_at IS NULL
            ORDER BY occurred_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<OutboxEventJpaEntity> lockPending(@Param("limit") int limit);

    long countByPublishedAtIsNull();

    /** When the oldest pending event happened, or {@code null} when nothing is pending. */
    @Query("SELECT MIN(e.occurredAt) FROM OutboxEventJpaEntity e WHERE e.publishedAt IS NULL")
    Instant oldestPendingOccurredAt();
}
