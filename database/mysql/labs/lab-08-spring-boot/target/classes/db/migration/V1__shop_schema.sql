-- Topic 102: Flyway owns the schema; Hibernate only validates it (ddl-auto: validate).
CREATE TABLE customer (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  email      VARCHAR(255) NOT NULL UNIQUE,
  full_name  VARCHAR(120) NOT NULL,
  country    VARCHAR(2)   NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE product (
  id       BIGINT AUTO_INCREMENT PRIMARY KEY,
  sku      VARCHAR(40)   NOT NULL UNIQUE,
  name     VARCHAR(200)  NOT NULL,
  price    DECIMAL(12,2) NOT NULL CHECK (price >= 0),
  stock    INT           NOT NULL CHECK (stock >= 0),
  version  BIGINT        NOT NULL DEFAULT 0
);

CREATE TABLE orders (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  customer_id BIGINT        NOT NULL,
  status      VARCHAR(20)   NOT NULL,
  total       DECIMAL(12,2) NOT NULL,
  created_at  TIMESTAMP(6)  NOT NULL,
  version     INT           NOT NULL DEFAULT 0,
  CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
  CONSTRAINT chk_orders_status CHECK (status IN ('NEW', 'PAID', 'SHIPPED', 'CANCELLED')),
  INDEX idx_orders_customer_created_id (customer_id, created_at, id)   -- keyset pagination (topic 57)
);

CREATE TABLE order_item (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id   BIGINT        NOT NULL,
  product_id BIGINT        NOT NULL,
  quantity   INT           NOT NULL CHECK (quantity > 0),
  unit_price DECIMAL(12,2) NOT NULL,
  CONSTRAINT fk_item_order   FOREIGN KEY (order_id)   REFERENCES orders (id) ON DELETE CASCADE,
  CONSTRAINT fk_item_product FOREIGN KEY (product_id) REFERENCES product (id)
);

CREATE TABLE payment (
  id       BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id BIGINT        NOT NULL,
  amount   DECIMAL(12,2) NOT NULL,
  status   VARCHAR(20)   NOT NULL,
  CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES orders (id)
);

CREATE TABLE audit_entry (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  message    VARCHAR(200) NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);
