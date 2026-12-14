# MySQL for Java Solution Architects — Documentation

A complete MySQL learning track, from RDBMS basics to production architecture with Java and Spring Boot.
Target version: **MySQL 8.4 LTS** (most content also applies to 8.0). Hands-on coding labs are in a separate folder: [`../labs/`](../labs/README.md).

## How each topic is written

Every topic follows the same shape:

- **Concept**: what it is and how it works.
- **Example**: SQL, config or Java you can run.
- **Architect's view**: trade-offs, when to use it, how it affects system design.
- **Pitfalls**: what breaks in production.

## Levels

| Level | File | Topics |
|-------|------|--------|
| 1 – Foundations | [01-foundations.md](01-foundations.md) | 1–10 |
| 2 – SQL and advanced querying | [02-sql-advanced-querying.md](02-sql-advanced-querying.md) | 11–22 |
| 3 – Internals and storage | [03-internals-and-storage.md](03-internals-and-storage.md) | 23–34 |
| 4 – Transactions and concurrency | [04-transactions-and-concurrency.md](04-transactions-and-concurrency.md) | 35–48 |
| 5 – Performance engineering | [05-performance-engineering.md](05-performance-engineering.md) | 49–62 |
| 6 – High availability and scalability | [06-high-availability-and-scalability.md](06-high-availability-and-scalability.md) | 63–77 |
| 7 – Security and enterprise operations | [07-security-and-operations.md](07-security-and-operations.md) | 78–89 |
| 8 – Java and Spring Boot integration | [08-java-spring-boot-integration.md](08-java-spring-boot-integration.md) | 90–107 |

## Running example schema

Most examples use one small e-commerce schema, so each level builds on the one before:

```sql
CREATE DATABASE shop CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE shop;

CREATE TABLE customer (
  id          BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  email       VARCHAR(255) NOT NULL UNIQUE,
  full_name   VARCHAR(120) NOT NULL,
  country     CHAR(2)      NOT NULL,
  created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE product (
  id     BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  sku    VARCHAR(40)   NOT NULL UNIQUE,
  name   VARCHAR(200)  NOT NULL,
  price  DECIMAL(12,2) NOT NULL CHECK (price >= 0),
  stock  INT           NOT NULL DEFAULT 0 CHECK (stock >= 0)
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
```

Quick start with Docker:

```bash
docker run -d --name mysql84 -p 3306:3306 -e MYSQL_ROOT_PASSWORD=root mysql:8.4
docker exec -it mysql84 mysql -uroot -proot
```
