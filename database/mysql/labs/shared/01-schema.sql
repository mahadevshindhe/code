-- Shared lab schema (same as docs/README.md, plus a few tables used by the labs).
CREATE DATABASE IF NOT EXISTS shop CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE shop;

CREATE TABLE customer (
  id          BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  email       VARCHAR(255) NOT NULL UNIQUE,
  full_name   VARCHAR(120) NOT NULL,
  country     CHAR(2)      NOT NULL,
  created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE category (
  id    INT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  name  VARCHAR(80) NOT NULL UNIQUE
);

CREATE TABLE product (
  id           BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  sku          VARCHAR(40)   NOT NULL UNIQUE,
  name         VARCHAR(200)  NOT NULL,
  category_id  INT UNSIGNED  NOT NULL,
  price        DECIMAL(12,2) NOT NULL CHECK (price >= 0),
  stock        INT           NOT NULL DEFAULT 0 CHECK (stock >= 0),
  CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES category(id)
);

CREATE TABLE orders (
  id           BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  customer_id  BIGINT UNSIGNED NOT NULL,
  status       ENUM('NEW','PAID','SHIPPED','CANCELLED') NOT NULL DEFAULT 'NEW',
  total        DECIMAL(12,2) NOT NULL DEFAULT 0,
  created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  version      INT NOT NULL DEFAULT 0,
  CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customer(id),
  INDEX idx_orders_customer_created (customer_id, created_at)
);

CREATE TABLE order_item (
  order_id    BIGINT UNSIGNED NOT NULL,
  product_id  BIGINT UNSIGNED NOT NULL,
  quantity    INT NOT NULL CHECK (quantity > 0),
  unit_price  DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (order_id, product_id),
  CONSTRAINT fk_item_order   FOREIGN KEY (order_id)   REFERENCES orders(id) ON DELETE CASCADE,
  CONSTRAINT fk_item_product FOREIGN KEY (product_id) REFERENCES product(id)
);

-- Self-referencing hierarchy for recursive CTEs (lab 02)
CREATE TABLE employee (
  id          INT UNSIGNED PRIMARY KEY,
  name        VARCHAR(80) NOT NULL,
  manager_id  INT UNSIGNED NULL,
  salary      DECIMAL(10,2) NOT NULL,
  CONSTRAINT fk_employee_manager FOREIGN KEY (manager_id) REFERENCES employee(id)
);

-- JSON attributes (lab 02)
CREATE TABLE product_attr (
  product_id BIGINT UNSIGNED PRIMARY KEY,
  attrs      JSON NOT NULL,
  CONSTRAINT fk_attr_product FOREIGN KEY (product_id) REFERENCES product(id)
);

-- Bank accounts for transaction / concurrency labs (lab 04)
CREATE TABLE account (
  id       INT UNSIGNED PRIMARY KEY,
  owner    VARCHAR(50) NOT NULL,
  balance  DECIMAL(12,2) NOT NULL CHECK (balance >= 0)
);
