package io.github.emmanuelml78.walletapi.shared.infrastructure.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A row of the transactional outbox. Features map their own events to this
 * generic shape; the payload is already-serialized JSON, so the outbox does not
 * need to know any feature's types.
 */
@Entity
@Table(name = "outbox_events")
public class OutboxEventJpaEntity {

    @Id
    private UUID id;
    @Column(name = "aggregate_type", nullable = false, length = 50)
    private String aggregateType;
    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;
    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String payload;
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEventJpaEntity() {
        // for JPA
    }

    public static OutboxEventJpaEntity pending(UUID id, String aggregateType, UUID aggregateId, String eventType,
                                               String payload, Instant occurredAt) {
        OutboxEventJpaEntity entity = new OutboxEventJpaEntity();
        entity.id = id;
        entity.aggregateType = aggregateType;
        entity.aggregateId = aggregateId;
        entity.eventType = eventType;
        entity.payload = payload;
        entity.occurredAt = occurredAt;
        return entity;
    }

    UUID id() {
        return id;
    }

    OutboxMessage toMessage() {
        return new OutboxMessage(id, eventType, aggregateId, payload, occurredAt);
    }

    void markPublished(Instant when) {
        this.publishedAt = when;
    }
}
