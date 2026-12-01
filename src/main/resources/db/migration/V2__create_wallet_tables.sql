-- A user owns at most one wallet. The balance can never be negative, even if
-- application code has a bug: the CHECK constraint is the last line of defense.
-- `version` backs optimistic locking (JPA @Version).
CREATE TABLE wallets (
    id         UUID           PRIMARY KEY,
    owner_id   UUID           NOT NULL REFERENCES users (id),
    currency   VARCHAR(3)     NOT NULL,
    balance    NUMERIC(19, 2) NOT NULL,
    version    BIGINT         NOT NULL,
    created_at TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uk_wallets_owner UNIQUE (owner_id),
    CONSTRAINT ck_wallets_balance_non_negative CHECK (balance >= 0)
);

-- Idempotency: a client may retry a deposit with the same key; the unique
-- constraint guarantees it is applied once even under concurrent retries.
CREATE TABLE deposits (
    id              UUID           PRIMARY KEY,
    wallet_id       UUID           NOT NULL REFERENCES wallets (id),
    amount          NUMERIC(19, 2) NOT NULL,
    currency        VARCHAR(3)     NOT NULL,
    idempotency_key VARCHAR(64)    NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uk_deposits_idempotency UNIQUE (wallet_id, idempotency_key),
    CONSTRAINT ck_deposits_amount_positive CHECK (amount > 0)
);

CREATE TABLE transfers (
    id               UUID           PRIMARY KEY,
    source_wallet_id UUID           NOT NULL REFERENCES wallets (id),
    target_wallet_id UUID           NOT NULL REFERENCES wallets (id),
    amount           NUMERIC(19, 2) NOT NULL,
    currency         VARCHAR(3)     NOT NULL,
    idempotency_key  VARCHAR(64)    NOT NULL,
    created_at       TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uk_transfers_idempotency UNIQUE (source_wallet_id, idempotency_key),
    CONSTRAINT ck_transfers_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_transfers_distinct_wallets CHECK (source_wallet_id <> target_wallet_id)
);

-- Append-only ledger: every balance change is recorded with the resulting balance,
-- so the history explains the current balance.
CREATE TABLE ledger_entries (
    id            UUID           PRIMARY KEY,
    wallet_id     UUID           NOT NULL REFERENCES wallets (id),
    type          VARCHAR(20)    NOT NULL,
    amount        NUMERIC(19, 2) NOT NULL,
    balance_after NUMERIC(19, 2) NOT NULL,
    currency      VARCHAR(3)     NOT NULL,
    reference_id  UUID           NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_ledger_entries_type CHECK (type IN ('DEPOSIT', 'TRANSFER_OUT', 'TRANSFER_IN'))
);

CREATE INDEX ix_ledger_entries_wallet_created ON ledger_entries (wallet_id, created_at DESC);
