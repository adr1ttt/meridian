CREATE TABLE stock (
    product_id UUID PRIMARY KEY,
    on_hand    INT         NOT NULL CHECK (on_hand >= 0),
    reserved   INT         NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Last line of defence: even a bug in the service cannot sell more than there is.
    CONSTRAINT stock_not_oversold CHECK (reserved BETWEEN 0 AND on_hand)
);

CREATE TABLE reservations (
    order_id   UUID PRIMARY KEY,
    status     TEXT        NOT NULL CHECK (status IN ('HELD', 'COMMITTED', 'RELEASED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE reservation_lines (
    order_id   UUID NOT NULL REFERENCES reservations (order_id),
    product_id UUID NOT NULL REFERENCES stock (product_id),
    quantity   INT  NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, product_id)
);
