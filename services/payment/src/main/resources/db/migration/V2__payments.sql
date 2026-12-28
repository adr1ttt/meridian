CREATE TABLE payments (
    order_id         UUID PRIMARY KEY,
    customer_id      UUID        NOT NULL,
    amount_cents     BIGINT      NOT NULL CHECK (amount_cents > 0),
    currency         CHAR(3)     NOT NULL,
    status           TEXT        NOT NULL CHECK (status IN ('OPEN', 'PROCESSING', 'SUCCEEDED', 'FAILED', 'CANCELLED')),
    cancel_requested BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE payment_attempts (
    id              UUID PRIMARY KEY,
    order_id        UUID        NOT NULL REFERENCES payments (order_id),
    idempotency_key TEXT        NOT NULL,
    card_token      TEXT        NOT NULL,
    status          TEXT        NOT NULL CHECK (status IN ('PROCESSING', 'SUCCEEDED', 'DECLINED')),
    decline_reason  TEXT,
    reference       TEXT UNIQUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at     TIMESTAMPTZ,
    UNIQUE (order_id, idempotency_key)
);

-- An order is charged once, whatever the application does.
CREATE UNIQUE INDEX one_successful_attempt ON payment_attempts (order_id) WHERE status = 'SUCCEEDED';
CREATE UNIQUE INDEX one_attempt_in_flight ON payment_attempts (order_id) WHERE status = 'PROCESSING';
