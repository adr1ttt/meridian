CREATE SEQUENCE order_numbers START 1001;
CREATE SEQUENCE invoice_numbers START 1;

CREATE TABLE orders (
    id              UUID PRIMARY KEY,
    number          TEXT        NOT NULL UNIQUE,
    customer_id     UUID        NOT NULL,
    customer_email  TEXT        NOT NULL,
    customer_name   TEXT        NOT NULL,
    idempotency_key TEXT        NOT NULL,
    request_hash    TEXT        NOT NULL,
    status          TEXT        NOT NULL CHECK (status IN (
        'PENDING', 'STOCK_RESERVED', 'AWAITING_PAYMENT', 'CONFIRMED', 'CANCELLING', 'CANCELLED')),
    cancel_reason   TEXT,
    currency        CHAR(3)     NOT NULL,
    subtotal_cents  BIGINT      NOT NULL,
    shipping_cents  BIGINT      NOT NULL,
    total_cents     BIGINT      NOT NULL,
    ship_name       TEXT        NOT NULL,
    ship_line1      TEXT        NOT NULL,
    ship_line2      TEXT,
    ship_city       TEXT        NOT NULL,
    ship_postcode   TEXT        NOT NULL,
    ship_country    TEXT        NOT NULL,
    hold_expires_at TIMESTAMPTZ,
    -- When to repeat the last command if no answer has come by then.
    resend_at       TIMESTAMPTZ NOT NULL DEFAULT now() + interval '1 minute',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (customer_id, idempotency_key)
);

CREATE INDEX orders_customer ON orders (customer_id, created_at DESC);
CREATE INDEX orders_open_holds ON orders (hold_expires_at) WHERE status IN ('STOCK_RESERVED', 'AWAITING_PAYMENT');
CREATE INDEX orders_unanswered ON orders (resend_at) WHERE status IN ('PENDING', 'STOCK_RESERVED', 'CANCELLING');

-- Name and price are copied, so later catalogue edits do not change old orders.
CREATE TABLE order_lines (
    order_id         UUID   NOT NULL REFERENCES orders (id),
    product_id       UUID   NOT NULL,
    slug             TEXT   NOT NULL,
    name             TEXT   NOT NULL,
    image            TEXT   NOT NULL,
    unit_price_cents BIGINT NOT NULL,
    quantity         INT    NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, product_id)
);

CREATE TABLE order_history (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id UUID        NOT NULL REFERENCES orders (id),
    step     TEXT        NOT NULL,
    at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX order_history_order ON order_history (order_id, id);

CREATE TABLE invoices (
    order_id          UUID PRIMARY KEY REFERENCES orders (id),
    number            TEXT        NOT NULL UNIQUE,
    payment_reference TEXT        NOT NULL,
    card              TEXT        NOT NULL,
    issued_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);
