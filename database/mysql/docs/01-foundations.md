# Level 1 – Foundations

Topics 1–10. Goal: speak the language of relational data and MySQL fluently before touching internals.

---

## 1. Introduction to MySQL architecture

**Concept.** MySQL is a client/server database with a layered design. The layer that parses and optimizes SQL is separate from the layer that stores data, and that split is the core of the architecture.

```
 ┌───────────────────────────────────────────────────────────┐
 │ Clients: JDBC (Connector/J), mysql CLI, MySQL Shell, apps │
 └───────────────────────────┬───────────────────────────────┘
                             │ TCP 3306 / X Protocol 33060 / socket
 ┌───────────────────────────▼───────────────────────────────┐
 │ CONNECTION LAYER  thread-per-connection, auth, TLS        │
 ├───────────────────────────────────────────────────────────┤
 │ SQL LAYER (server)                                        │
 │   Parser → Resolver → Optimizer (cost-based) → Executor   │
 │   Data dictionary, binlog, privileges, stored programs    │
 ├───────────────────── Storage Engine API (handler) ────────┤
 │ STORAGE ENGINES  InnoDB (default) | MyISAM | Memory | ... │
 ├───────────────────────────────────────────────────────────┤
 │ FILES  .ibd tablespaces, redo log, undo, binlog, ibdata1  │
 └───────────────────────────────────────────────────────────┘
```

- **Connection layer**: each client connection gets one server thread. The thread pool plugin exists only in Enterprise and Percona builds. Connections are expensive, which is why Java apps use a connection pool (topic 56).
- **SQL layer**: engine-independent. It parses, checks privileges, optimizes, and drives execution.
- **Storage engine**: pluggable. InnoDB gives transactions, row locks, MVCC and crash recovery.
- **Data dictionary**: since 8.0 it is stored transactionally in InnoDB. The old `.frm` files are gone.

**Example.**
```sql
SELECT VERSION();
SHOW ENGINES;
SHOW VARIABLES LIKE 'default_storage_engine';
SHOW PROCESSLIST;              -- one row per connection/thread
```

**Architect's view.** MySQL scales reads well, scales writes vertically, and scales writes horizontally only through sharding. It is a single-primary system by design: plan HA (Level 6) and connection budgets (Level 5) from day one.

**Pitfalls.** Treating the connection count as free. Each connection costs memory (per-thread buffers), and `max_connections` defaults to 151.

---

## 2. RDBMS concepts

**Concept.** A relational database stores data as **relations** (tables) of **tuples** (rows) with typed **attributes** (columns). The key ideas:

| Concept | Meaning |
|---|---|
| Relation | A set of rows that share a schema |
| Key | A column set that identifies a row |
| Integrity | Constraints the DB enforces (PK, FK, CHECK, NOT NULL) |
| Set-based ops | SQL works on sets of rows, not one row at a time |
| ACID | Atomicity, Consistency, Isolation, Durability (topic 35) |
| Declarative | You say *what* you want; the optimizer decides *how* |

**Architect's view.** Choose an RDBMS when you need strong consistency, ad-hoc querying, joins across entities, and enforced integrity. Choose another store when the access pattern is purely key/value at massive scale, the data is a graph traversal, or the data is documents with no stable shape.

**Pitfalls.** Doing row-by-row work in Java loops ("RBAR", row by agonizing row) where one set-based SQL statement would do it in one round trip.

---

## 3. Database, tables, rows and columns

**Concept.** In MySQL, **database = schema**. They are synonyms. A server instance hosts many schemas, a schema holds tables, views and routines, a table has columns, and rows are the data.

```sql
CREATE DATABASE shop CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SHOW DATABASES;
USE shop;
SHOW TABLES;
DESCRIBE customer;
SHOW CREATE TABLE customer\G

-- metadata is queryable
SELECT table_name, table_rows, data_length, index_length
FROM information_schema.tables WHERE table_schema = 'shop';
```

**Architect's view.**
- Always use `utf8mb4` (real UTF-8, including emoji). The old `utf8` is 3-byte `utf8mb3`.
- Use naming conventions (snake_case, singular or plural, but consistent) and enforce them in code review and migrations.
- One schema per microservice (topic 103) is the usual boundary.

**Pitfalls.** Table names are case-sensitive on Linux and case-insensitive on Windows and macOS (`lower_case_table_names`). Stick to lowercase names.

---

## 4. Data types and constraints

**Concept.** Choosing the smallest correct type keeps rows narrow. Narrow rows mean more rows per 16 KB page, more rows in the buffer pool, and faster queries.

| Category | Types | Guidance |
|---|---|---|
| Integer | TINYINT(1B), SMALLINT(2), MEDIUMINT(3), INT(4), BIGINT(8) | `BIGINT UNSIGNED` for IDs that can grow large |
| Exact decimal | `DECIMAL(p,s)` | **Money is always DECIMAL**, never FLOAT/DOUBLE |
| Approximate | FLOAT, DOUBLE | Scientific data only |
| String | `CHAR(n)`, `VARCHAR(n)`, `TEXT`, `MEDIUMTEXT` | CHAR for fixed codes (country), VARCHAR otherwise |
| Binary | `BINARY(16)`, `VARBINARY`, `BLOB` | `BINARY(16)` for UUIDs |
| Date/time | `DATE`, `DATETIME(6)`, `TIMESTAMP(6)`, `TIME`, `YEAR` | See below |
| Boolean | `BOOLEAN` = `TINYINT(1)` | Maps to Java `boolean` |
| Enum/Set | `ENUM`, `SET` | Fine for stable lists; changing them needs DDL |
| JSON | `JSON` | Binary format, validated (topic 22) |
| Spatial | `POINT`, `GEOMETRY` | With SRID and spatial indexes |

**DATETIME vs TIMESTAMP**: `TIMESTAMP` is stored as UTC and converted using the session time zone. Its range ends in 2038. `DATETIME` is stored as written, with no zone conversion, and its range runs to year 9999. For Java, store UTC in `DATETIME(6)` or `TIMESTAMP(6)`, set `connectionTimeZone=UTC` in the JDBC URL, and map to `Instant`, `OffsetDateTime` or `LocalDateTime`.

**UUID keys:** store them as `BINARY(16)` with `UUID_TO_BIN(UUID(), 1)`. The `1` swaps the time bits so inserts stay roughly ordered (see topic 30).

```sql
CREATE TABLE payment (
  id          BINARY(16)    PRIMARY KEY DEFAULT (UUID_TO_BIN(UUID(), 1)),
  amount      DECIMAL(12,2) NOT NULL,
  currency    CHAR(3)       NOT NULL,
  paid_at     DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6))
);
SELECT BIN_TO_UUID(id, 1) FROM payment;
```

**Pitfalls.** `INT(11)` display width is meaningless (deprecated). Do not use `VARCHAR(255)` everywhere without thought: it affects memory in temp tables and index prefix limits. Do not use `FLOAT` for money.

---

## 5. Primary keys and foreign keys

**Concept.**
- **Primary key (PK)**: unique, not null, one per table. In InnoDB the PK *is* the clustered index: rows are physically stored in PK order (topic 30).
- **Foreign key (FK)**: a column referencing another table's PK or unique key. InnoDB enforces it and requires an index on the FK column (it creates one automatically if missing).

```sql
CREATE TABLE orders (
  id          BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  customer_id BIGINT UNSIGNED NOT NULL,
  CONSTRAINT fk_orders_customer
    FOREIGN KEY (customer_id) REFERENCES customer(id)
    ON DELETE RESTRICT ON UPDATE CASCADE
);
```

Referential actions: `RESTRICT` / `NO ACTION` (the default; reject the change), `CASCADE`, `SET NULL`, `SET DEFAULT` (not supported by InnoDB).

**Surrogate vs natural keys.** Prefer a surrogate (`AUTO_INCREMENT` or ordered UUID) as the PK, and enforce natural keys (email, SKU) with `UNIQUE`. Natural keys change; PKs should not.

**Architect's view.**
- Auto-increment: compact and sequential (fast inserts), but guessable, and it needs coordination across shards.
- UUIDv7 or ordered UUID: globally unique, so it can be generated in the app before insert (useful for the outbox and idempotency), but it costs 16 bytes, and that cost is repeated in every secondary index.
- FKs cost a lock check on the parent row for every child insert. Many high-scale shops drop FKs on hot tables and enforce integrity in the app. Keep FKs unless you have measured the cost.
- **FKs cannot cross databases in a sharded or microservice world.** That is one more reason to design services around aggregates.

**Pitfalls.** `ON DELETE CASCADE` on large trees can lock millions of rows. Cascaded changes are **not written to the binlog as separate events** and **do not fire triggers**.

---

## 6. Unique, check and not-null constraints

```sql
CREATE TABLE app_user (
  id        BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  email     VARCHAR(255) NOT NULL,
  username  VARCHAR(50)  NOT NULL,
  age       TINYINT UNSIGNED,
  status    VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE',
  CONSTRAINT uq_user_email    UNIQUE (email),
  CONSTRAINT uq_user_username UNIQUE (username),
  CONSTRAINT chk_user_age     CHECK (age BETWEEN 13 AND 120),
  CONSTRAINT chk_user_status  CHECK (status IN ('ACTIVE','LOCKED','DELETED'))
);
```

- **NOT NULL**: the column must have a value. Use it everywhere a null makes no sense: it simplifies queries, Java mapping and indexes.
- **UNIQUE**: backed by a unique index. **Multiple NULLs are allowed** in a unique column.
- **CHECK**: enforced since 8.0.16 (earlier versions parsed it and ignored it). It cannot reference other tables or non-deterministic functions.

**Architect's view.** Constraints are the last line of defence. Bean Validation in Java is not enough, because other writers (scripts, other services, ops) bypass it. Catch `DataIntegrityViolationException` (Spring), or SQLState `23000` with vendor error 1062 for duplicate key, and map it to a 409 Conflict.

**Pitfalls.** Soft-delete plus a unique email collide when a user re-registers. Fix it with a generated column, `UNIQUE (email, deleted_marker)`, where the marker is NULL for active rows.

---

## 7. Normalization (1NF, 2NF, 3NF, BCNF)

**Concept.** Normalization removes redundancy so each fact is stored once. That prevents update, insert and delete anomalies.

| Form | Rule | Violation example | Fix |
|---|---|---|---|
| **1NF** | Atomic values, no repeating groups | `phones = '111,222'` | Child table `customer_phone` |
| **2NF** | 1NF + no partial dependency on part of a composite key | `order_item(order_id, product_id, product_name)`: name depends only on product_id | Move name to `product` |
| **3NF** | 2NF + no transitive dependency (non-key → non-key) | `customer(id, zip, city)`: city depends on zip | `zip_code(zip, city)` table |
| **BCNF** | Every determinant is a candidate key | `class(student, course, teacher)` where teacher → course | Split into `(teacher, course)` and `(student, teacher)` |

Worked example: unnormalized → 3NF:

```
ORDER(order_id, date, cust_name, cust_email, [sku, prod_name, qty, price]*)
 → 1NF: ORDER_LINE(order_id, sku, date, cust_name, cust_email, prod_name, qty, price)
 → 2NF: ORDER(order_id, date, cust_email, cust_name)
        ORDER_LINE(order_id, sku, qty, unit_price)
        PRODUCT(sku, prod_name, price)
 → 3NF: ORDER(order_id, date, customer_id)
        CUSTOMER(customer_id, email, name)
```

Note that `order_item.unit_price` is **not** redundant. It records the price *at order time*, which is a different fact from `product.price`.

**Architect's view.** Aim for 3NF in OLTP systems. Denormalize deliberately, and only for measured read paths (topic 8).

---

## 8. Denormalization

**Concept.** Deliberately storing redundant or derived data to avoid joins or aggregates on hot read paths.

Common techniques:
- **Duplicated column**: `orders.customer_country` to filter without a join.
- **Precomputed aggregate**: `orders.total`, `product.review_count`.
- **Summary or reporting tables**: `daily_sales(day, product_id, qty, revenue)`.
- **JSON snapshot**: the order stores the shipping address as it was at purchase time.
- **Read models (CQRS)**: a separate projection built from events (topic 106).

How to keep the copies consistent:

| Method | Consistency | Notes |
|---|---|---|
| Same transaction in the app | Strong | Simple; adds write latency |
| Trigger | Strong | Hidden logic; hard to test |
| Scheduled batch | Eventual | Good for reporting |
| CDC (Debezium on binlog) / events | Eventual | Scales; decoupled |

```sql
-- keep order total in sync inside the same transaction
UPDATE orders o
SET o.total = (SELECT SUM(quantity * unit_price) FROM order_item WHERE order_id = o.id)
WHERE o.id = ?;
```

**Pitfalls.** Every redundant copy is a consistency bug waiting to happen. Document who owns each derived field and how it is recomputed.

---

## 9. ER diagrams and data modelling

**Concept.** Model in three passes:
1. **Conceptual**: entities and relationships (business language).
2. **Logical**: attributes, keys, cardinalities, normalization.
3. **Physical**: MySQL types, indexes, partitioning, engine.

Cardinality notation (crow's foot):

```mermaid
erDiagram
    CUSTOMER ||--o{ ORDERS : places
    ORDERS   ||--|{ ORDER_ITEM : contains
    PRODUCT  ||--o{ ORDER_ITEM : "appears in"
    CUSTOMER {
      bigint id PK
      varchar email UK
      varchar full_name
    }
    ORDERS {
      bigint id PK
      bigint customer_id FK
      enum status
      decimal total
    }
    ORDER_ITEM {
      bigint order_id PK,FK
      bigint product_id PK,FK
      int quantity
    }
    PRODUCT {
      bigint id PK
      varchar sku UK
      decimal price
    }
```

Relationship patterns:
- **1:1**: share the PK, or a unique FK (`user` ↔ `user_profile`).
- **1:N**: FK on the "many" side.
- **M:N**: a junction table with a composite PK (`order_item`, `student_course`).
- **Self-reference**: `employee.manager_id → employee.id` (query it with a recursive CTE, topic 16).
- **Inheritance**: single table, joined tables, or table-per-class. These map to JPA `@Inheritance` strategies.

**Tools.** MySQL Workbench (forward and reverse engineering), dbdiagram.io, Mermaid in Markdown.

**Architect's view.** Model around **aggregates** (DDD): an order and its items change together; a customer is a separate aggregate. Aggregate boundaries become transaction boundaries, JPA cascade boundaries and, later, service boundaries.

---

## 10. SQL fundamentals: DDL, DML, DQL, DCL and TCL

| Sub-language | Statements | Transactional? |
|---|---|---|
| **DDL** – Data Definition | `CREATE`, `ALTER`, `DROP`, `TRUNCATE`, `RENAME` | **No** – implicit commit |
| **DML** – Data Manipulation | `INSERT`, `UPDATE`, `DELETE`, `REPLACE`, `MERGE` via `INSERT ... ON DUPLICATE KEY UPDATE` | Yes |
| **DQL** – Data Query | `SELECT` | Yes (reads a snapshot) |
| **DCL** – Data Control | `GRANT`, `REVOKE`, `CREATE USER`, `CREATE ROLE` | Implicit commit |
| **TCL** – Transaction Control | `START TRANSACTION`, `COMMIT`, `ROLLBACK`, `SAVEPOINT` | – |

```sql
-- DDL
ALTER TABLE customer ADD COLUMN phone VARCHAR(20) NULL, ALGORITHM=INSTANT;
-- DML
INSERT INTO customer (email, full_name, country) VALUES ('a@x.io', 'Ann', 'IN');
-- DQL
SELECT id, email FROM customer WHERE country = 'IN';
-- DCL
GRANT SELECT, INSERT, UPDATE, DELETE ON shop.* TO 'shop_app'@'%';
-- TCL
START TRANSACTION;
  UPDATE product SET stock = stock - 1 WHERE id = 10 AND stock > 0;
  SAVEPOINT after_stock;
  INSERT INTO orders (customer_id) VALUES (1);
ROLLBACK TO SAVEPOINT after_stock;
COMMIT;
```

**Pitfalls.** DDL inside a transaction **commits it implicitly**. Never mix schema changes into business transactions, and keep migrations (Flyway) separate. `TRUNCATE` is DDL: it cannot be rolled back and it resets `AUTO_INCREMENT`.
