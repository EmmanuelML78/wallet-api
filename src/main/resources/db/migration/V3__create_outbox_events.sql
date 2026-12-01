-- Transactional outbox: events are inserted in the same transaction as the state
-- change that produced them, so a committed change always has its event and a
-- rolled-back change never does. A separate relay publishes the unpublished rows
-- and stamps `published_at`; delivery is therefore at-least-once.
CREATE TABLE outbox_events (
    id             UUID         PRIMARY KEY,
    aggregate_type VARCHAR(50)  NOT NULL,
    aggregate_id   UUID         NOT NULL,
    event_type     VARCHAR(100) NOT NULL,
    payload        JSONB        NOT NULL,
    occurred_at    TIMESTAMPTZ  NOT NULL,
    published_at   TIMESTAMPTZ
);

-- The relay only ever scans pending rows, oldest first; a partial index keeps
-- that scan small no matter how many events have already been published.
CREATE INDEX ix_outbox_events_pending ON outbox_events (occurred_at) WHERE published_at IS NULL;
