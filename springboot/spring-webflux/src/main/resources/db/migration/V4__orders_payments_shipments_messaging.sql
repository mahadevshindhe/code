-- Stage 6: orders (saga state), payments, shipments, and the messaging tables (outbox, processed events).

CREATE TABLE orders (
    id               UUID PRIMARY KEY,
    customer_id      UUID          NOT NULL REFERENCES customers (id),
    idempotency_key  VARCHAR(64)   NOT NULL,
    status           VARCHAR(16)   NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED')),
    saga_step        VARCHAR(24)   NOT NULL,
    total_amount     NUMERIC(19,2) NOT NULL CHECK (total_amount >= 0),
    currency         CHAR(3)       NOT NULL,
    carrier          VARCHAR(32)   NOT NULL,
    payment_reference VARCHAR(64),
    tracking_number  VARCHAR(64),
    failure_reason   VARCHAR(500),
    version          BIGINT        NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL,
    updated_at       TIMESTAMPTZ   NOT NULL,
    -- A retried POST with the same Idempotency-Key finds the first order instead of creating a second
    CONSTRAINT orders_idempotency_key UNIQUE (customer_id, idempotency_key)
);
-- Keyset (cursor) pagination: "my orders, newest first"
CREATE INDEX orders_customer_newest_idx ON orders (customer_id, created_at DESC, id DESC);

CREATE TABLE order_lines (
    order_id    UUID          NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id  UUID          NOT NULL REFERENCES products (id),
    quantity    INTEGER       NOT NULL CHECK (quantity > 0),
    unit_price  NUMERIC(19,2) NOT NULL,
    PRIMARY KEY (order_id, product_id)
);

CREATE TABLE payments (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id         UUID          NOT NULL UNIQUE,
    amount           NUMERIC(19,2) NOT NULL,
    currency         CHAR(3)       NOT NULL,
    status           VARCHAR(16)   NOT NULL CHECK (status IN ('AUTHORIZED', 'DECLINED', 'VOIDED')),
    gateway_reference VARCHAR(64),
    failure_reason   VARCHAR(500),
    created_at       TIMESTAMPTZ   NOT NULL,
    updated_at       TIMESTAMPTZ   NOT NULL
);

CREATE TABLE shipments (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id         UUID        NOT NULL UNIQUE,
    carrier          VARCHAR(32) NOT NULL,
    tracking_number  VARCHAR(64) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL
);

-- Transactional outbox: written in the same transaction as the state change it announces
CREATE TABLE outbox_events (
    id            UUID PRIMARY KEY,
    topic         VARCHAR(100) NOT NULL,
    message_key   VARCHAR(100) NOT NULL,
    event_type    VARCHAR(64)  NOT NULL,
    envelope      TEXT         NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    published_at  TIMESTAMPTZ
);
-- Partial index: the relay only ever looks at the (small) unpublished tail
CREATE INDEX outbox_unpublished_idx ON outbox_events (created_at) WHERE published_at IS NULL;

-- Idempotent consumers: one row per (consumer group, event) in the same transaction as the effect
CREATE TABLE processed_events (
    consumer      VARCHAR(64) NOT NULL,
    event_id      UUID        NOT NULL,
    processed_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (consumer, event_id)
);
