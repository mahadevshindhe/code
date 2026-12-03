-- Inventory context: stock per product, and reservations (one per order) with lines.

CREATE TABLE inventory_items (
    product_id  UUID PRIMARY KEY REFERENCES products (id),
    on_hand     INTEGER     NOT NULL CHECK (on_hand >= 0),
    reserved    INTEGER     NOT NULL CHECK (reserved >= 0),
    version     BIGINT      NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    -- The invariant the whole reservation flow relies on, enforced by the database
    CONSTRAINT inventory_not_oversold CHECK (reserved <= on_hand)
);

CREATE TABLE inventory_reservations (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id    UUID        NOT NULL,
    status      VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'RELEASED', 'COMMITTED')),
    version     BIGINT      NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    -- One reservation per order: a redelivered "reserve" command cannot reserve twice
    CONSTRAINT inventory_reservations_order_key UNIQUE (order_id)
);

CREATE TABLE inventory_reservation_lines (
    reservation_id  UUID    NOT NULL REFERENCES inventory_reservations (id) ON DELETE CASCADE,
    product_id      UUID    NOT NULL REFERENCES inventory_items (product_id),
    quantity        INTEGER NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (reservation_id, product_id)
);

CREATE INDEX inventory_items_available_idx ON inventory_items ((on_hand - reserved));
