-- Customer and catalog contexts. The application also validates these invariants;
-- the constraints are the last line of defence against races and other writers.

CREATE TABLE customers (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email       VARCHAR(254) NOT NULL,
    full_name   VARCHAR(200) NOT NULL,
    phone       VARCHAR(32),
    status      VARCHAR(16)  NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    version     BIGINT       NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    -- Uniqueness is enforced here, not by a "check then insert" in code (that races)
    CONSTRAINT customers_email_key UNIQUE (email)
);
CREATE INDEX customers_status_created_idx ON customers (status, created_at DESC);

CREATE TABLE products (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sku             VARCHAR(64)    NOT NULL,
    name            VARCHAR(200)   NOT NULL,
    description     VARCHAR(2000),
    category        VARCHAR(64)    NOT NULL,
    price_amount    NUMERIC(19, 2) NOT NULL CHECK (price_amount >= 0),
    price_currency  CHAR(3)        NOT NULL,
    active          BOOLEAN        NOT NULL,
    version         BIGINT         NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL,
    CONSTRAINT products_sku_key UNIQUE (sku)
);
CREATE INDEX products_category_active_idx ON products (category, active);
