CREATE TABLE categories (
    slug     TEXT PRIMARY KEY,
    name     TEXT NOT NULL,
    position INT  NOT NULL
);

CREATE TABLE products (
    id          UUID PRIMARY KEY,
    slug        TEXT        NOT NULL UNIQUE,
    name        TEXT        NOT NULL,
    category    TEXT        NOT NULL REFERENCES categories (slug),
    summary     TEXT        NOT NULL,
    description TEXT        NOT NULL,
    material    TEXT        NOT NULL,
    dimensions  TEXT        NOT NULL,
    price_cents BIGINT      NOT NULL CHECK (price_cents > 0),
    image       TEXT        NOT NULL,
    featured    BOOLEAN     NOT NULL DEFAULT FALSE,
    active      BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    search      TSVECTOR GENERATED ALWAYS AS (
        setweight(to_tsvector('english', name), 'A') ||
        setweight(to_tsvector('english', summary || ' ' || material), 'B') ||
        setweight(to_tsvector('english', description), 'C')
    ) STORED
);

CREATE INDEX products_search ON products USING GIN (search);
CREATE INDEX products_category ON products (category) WHERE active;
