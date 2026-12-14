-- Topic 104: transactional outbox, written in the same transaction as the business change.
CREATE TABLE outbox_event (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  aggregate_type VARCHAR(50)  NOT NULL,
  aggregate_id   VARCHAR(64)  NOT NULL,
  event_type     VARCHAR(100) NOT NULL,
  payload        JSON         NOT NULL,
  created_at     TIMESTAMP(6) NOT NULL,
  published_at   TIMESTAMP(6) NULL,
  INDEX idx_outbox_unpublished (published_at, id)
);

-- Topic 106: consumer-side idempotency ("inbox") and a denormalized read model.
CREATE TABLE processed_event (
  event_id     BIGINT PRIMARY KEY,
  processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE customer_order_stats (
  customer_id   BIGINT PRIMARY KEY,
  order_count   INT           NOT NULL,
  total_spent   DECIMAL(14,2) NOT NULL,
  last_order_at TIMESTAMP(6)  NOT NULL
);
