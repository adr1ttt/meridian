CREATE TABLE notifications (
    id            UUID PRIMARY KEY,
    customer_id   UUID        NOT NULL,
    email         TEXT        NOT NULL,
    order_id      UUID        NOT NULL,
    title         TEXT        NOT NULL,
    body          TEXT        NOT NULL,
    read_at       TIMESTAMPTZ,
    emailed_at    TIMESTAMPTZ,
    email_tries   INT         NOT NULL DEFAULT 0,
    next_email_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX notifications_customer ON notifications (customer_id, created_at DESC);
CREATE INDEX notifications_unsent ON notifications (next_email_at) WHERE emailed_at IS NULL;
