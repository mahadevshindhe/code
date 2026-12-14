# Level 2 – SQL and Advanced Querying

Topics 11–22. Goal: write correct, set-based SQL and know which construct fits which problem.

---

## 11. SELECT, INSERT, UPDATE, DELETE

```sql
-- SELECT: name columns explicitly (never SELECT * in application code)
SELECT id, email, full_name FROM customer WHERE country = 'IN' LIMIT 20;

-- INSERT: multi-row (one round trip)
INSERT INTO product (sku, name, price, stock) VALUES
  ('SKU-1', 'Keyboard', 49.90, 100),
  ('SKU-2', 'Mouse',    19.90, 250);

-- UPSERT (MySQL dialect). The VALUES() function is deprecated; use a row alias
INSERT INTO product (sku, name, price, stock) VALUES ('SKU-1', 'Keyboard', 44.90, 10) AS new
ON DUPLICATE KEY UPDATE price = new.price, stock = product.stock + new.stock;

-- INSERT IGNORE: skips rows that violate unique keys (and silences other errors too: use sparingly)
-- INSERT ... SELECT
INSERT INTO daily_sales (day, product_id, qty)
SELECT DATE(o.created_at), oi.product_id, SUM(oi.quantity)
FROM orders o JOIN order_item oi ON oi.order_id = o.id
WHERE o.created_at >= CURDATE() - INTERVAL 1 DAY AND o.created_at < CURDATE()
GROUP BY 1, 2;

-- UPDATE with a guard (atomic, no read-modify-write race)
UPDATE product SET stock = stock - 2 WHERE id = 10 AND stock >= 2;   -- check affected rows = 1

-- Multi-table UPDATE / DELETE
UPDATE orders o JOIN customer c ON c.id = o.customer_id
SET o.status = 'CANCELLED' WHERE c.email = 'fraud@x.io' AND o.status = 'NEW';

DELETE oi FROM order_item oi JOIN orders o ON o.id = oi.order_id WHERE o.status = 'CANCELLED';
```

**Architect's view.** The conditional `UPDATE ... WHERE stock >= n` and a check on the affected-row count is the simplest correct concurrency pattern. It needs no explicit lock. Prefer it over `SELECT` then `UPDATE` in Java.

**Pitfalls.**
- An `UPDATE` or `DELETE` without `WHERE` changes every row. Enable `--safe-updates` (`sql_safe_updates=1`) in interactive sessions.
- Large `DELETE`s hold locks and bloat undo. Delete in batches (`LIMIT 5000` in a loop) or drop whole partitions instead.
- `REPLACE` is delete plus insert: it fires delete triggers, changes the PK of auto-increment rows, and breaks FKs. Prefer `ON DUPLICATE KEY UPDATE`.

---

## 12. WHERE, GROUP BY, HAVING, ORDER BY

**Logical execution order** (it explains most "why doesn't this work" questions):

```
FROM / JOIN → WHERE → GROUP BY → HAVING → WINDOW → SELECT → DISTINCT → ORDER BY → LIMIT
```

```sql
SELECT c.country, COUNT(*) AS orders, SUM(o.total) AS revenue
FROM orders o JOIN customer c ON c.id = o.customer_id
WHERE o.created_at >= '2026-01-01'          -- filters rows (can use indexes)
  AND o.status <> 'CANCELLED'
GROUP BY c.country
HAVING SUM(o.total) > 10000                 -- filters groups
ORDER BY revenue DESC                        -- alias allowed (SELECT ran before ORDER BY)
LIMIT 10;
```

- `WHERE` cannot reference aggregates; `HAVING` can.
- Put non-aggregate filters in `WHERE`, not `HAVING`, so they run before grouping.
- `ONLY_FULL_GROUP_BY` (on by default) rejects selecting non-grouped, non-aggregated columns. Keep it on.
- NULL logic: `col = NULL` is never true. Use `IS NULL`, or the null-safe `<=>`.
- `ORDER BY` without `LIMIT` on a large result is a sort cost the app often does not need.

**Sargability.** Keep the indexed column bare on one side of the comparison:

| Not sargable (no index) | Sargable |
|---|---|
| `WHERE YEAR(created_at) = 2026` | `WHERE created_at >= '2026-01-01' AND created_at < '2027-01-01'` |
| `WHERE price * 1.18 > 100` | `WHERE price > 100 / 1.18` |
| `WHERE email LIKE '%@x.io'` | Reverse-string generated column, or full-text search |
| `WHERE CAST(phone AS UNSIGNED) = 123` | Compare with the same type as the column |

---

## 13. Joins: INNER, LEFT, RIGHT and CROSS

```
INNER JOIN: only matching rows          A ∩ B
LEFT JOIN:  all of A, B's columns NULL if no match
RIGHT JOIN: all of B (rewrite as LEFT for readability)
CROSS JOIN: Cartesian product A × B
```

MySQL has **no FULL OUTER JOIN**. Emulate it with `LEFT JOIN ... UNION ... RIGHT JOIN`.

```sql
-- INNER: orders with their customer
SELECT o.id, c.email FROM orders o INNER JOIN customer c ON c.id = o.customer_id;

-- LEFT + IS NULL = anti-join: customers who never ordered
SELECT c.id, c.email
FROM customer c LEFT JOIN orders o ON o.customer_id = c.id
WHERE o.id IS NULL;

-- A filter on the right table belongs in ON, not WHERE, or LEFT turns into INNER
SELECT c.id, COUNT(o.id)
FROM customer c LEFT JOIN orders o ON o.customer_id = c.id AND o.status = 'PAID'
GROUP BY c.id;

-- CROSS: generate a calendar × product grid for a report
SELECT d.day, p.id FROM calendar d CROSS JOIN product p;

-- Self join
SELECT e.name, m.name AS manager FROM employee e LEFT JOIN employee m ON m.id = e.manager_id;
```

**How MySQL executes joins.** Nested-loop join, using an index lookup on the inner table, so **always index FK columns**. Since 8.0.18 MySQL also uses a **hash join** for equi-joins without a usable index. Batched Key Access and Multi-Range Read help with range lookups.

**Pitfalls.** Joining two 1:N children of the same parent multiplies rows (order × items × payments). Aggregate each child in a subquery or CTE first.

---

## 14. Subqueries and correlated subqueries

```sql
-- Scalar subquery
SELECT id, price, (SELECT AVG(price) FROM product) AS avg_price FROM product;

-- IN subquery (MySQL turns it into a semi-join)
SELECT * FROM customer WHERE id IN (SELECT customer_id FROM orders WHERE total > 1000);

-- Derived table (subquery in FROM)
SELECT country, avg_total FROM (
  SELECT c.country, AVG(o.total) AS avg_total
  FROM orders o JOIN customer c ON c.id = o.customer_id GROUP BY c.country
) t WHERE avg_total > 100;

-- Correlated: references the outer row; logically runs once per outer row
SELECT p.id, p.name FROM product p
WHERE p.price > (SELECT AVG(p2.price) FROM product p2 WHERE p2.category_id = p.category_id);

-- EXISTS / NOT EXISTS: stops at the first match; NULL-safe
SELECT c.* FROM customer c
WHERE NOT EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id);

-- LATERAL derived table (8.0.14+): "top 3 orders per customer"
SELECT c.id, t.id AS order_id, t.total
FROM customer c,
LATERAL (SELECT o.id, o.total FROM orders o WHERE o.customer_id = c.id
         ORDER BY o.total DESC LIMIT 3) t;
```

**Pitfalls.** `NOT IN (subquery)` returns **no rows** if the subquery yields any NULL. Use `NOT EXISTS`. Modern MySQL optimizes most `IN` and `EXISTS` subqueries into semi-joins and anti-joins, but check with `EXPLAIN` (topic 50).

---

## 15. CTE (Common Table Expressions)

**Concept.** `WITH name AS (...)` gives a subquery a name. It reads top to bottom, can be referenced several times, and can be materialized once.

```sql
WITH paid AS (
  SELECT customer_id, SUM(total) AS spent
  FROM orders WHERE status = 'PAID' GROUP BY customer_id
),
vip AS (
  SELECT customer_id FROM paid WHERE spent > 5000
)
SELECT c.email, p.spent
FROM vip v JOIN paid p USING (customer_id) JOIN customer c ON c.id = v.customer_id
ORDER BY p.spent DESC;
```

**Architect's view.** CTEs make complex reporting SQL reviewable. They also work in `UPDATE`, `DELETE` and `INSERT ... SELECT`. The optimizer may merge a CTE into the outer query or materialize it; `EXPLAIN` shows which.

---

## 16. Recursive CTE

**Concept.** An anchor member plus a recursive member joined with `UNION ALL`. It is used for hierarchies, graphs and series.

```sql
-- Org chart: everyone under manager 1, with depth and path
WITH RECURSIVE org AS (
  SELECT id, name, manager_id, 0 AS depth, CAST(name AS CHAR(1000)) AS path
  FROM employee WHERE id = 1                          -- anchor
  UNION ALL
  SELECT e.id, e.name, e.manager_id, o.depth + 1, CONCAT(o.path, ' > ', e.name)
  FROM employee e JOIN org o ON e.manager_id = o.id   -- recursive step
)
SELECT * FROM org ORDER BY path;

-- Generate a date series (fill gaps in reports)
WITH RECURSIVE days AS (
  SELECT DATE '2026-01-01' AS d
  UNION ALL SELECT d + INTERVAL 1 DAY FROM days WHERE d < '2026-01-31'
)
SELECT d.d, COALESCE(SUM(o.total), 0)
FROM days d LEFT JOIN orders o ON DATE(o.created_at) = d.d
GROUP BY d.d;
```

**Pitfalls.** Recursion stops at `cte_max_recursion_depth` (default 1000). Cyclic data loops forever unless you track visited nodes in the path. Size the `CAST(... AS CHAR(n))` in the anchor, because the anchor fixes the column type.

**Alternatives for hierarchies:** adjacency list + recursive CTE (simple writes), closure table (fast reads), materialized path (`/1/4/9/`), nested sets.

---

## 17. Window functions

**Concept.** A window function computes over a "window" of related rows **without collapsing them**, unlike `GROUP BY`.

```
function() OVER (PARTITION BY ... ORDER BY ... ROWS|RANGE BETWEEN ... AND ...)
```

```sql
SELECT
  o.id, o.customer_id, o.total, o.created_at,
  ROW_NUMBER() OVER w                    AS rn,          -- 1,2,3 unique
  RANK()       OVER (PARTITION BY o.customer_id ORDER BY o.total DESC) AS rnk,  -- 1,1,3
  DENSE_RANK() OVER (PARTITION BY o.customer_id ORDER BY o.total DESC) AS drnk, -- 1,1,2
  SUM(o.total) OVER (PARTITION BY o.customer_id ORDER BY o.created_at
                     ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running_total,
  AVG(o.total) OVER (PARTITION BY o.customer_id ORDER BY o.created_at
                     ROWS BETWEEN 6 PRECEDING AND CURRENT ROW) AS moving_avg_7,
  LAG(o.total)  OVER w AS prev_total,
  LEAD(o.created_at) OVER w AS next_order_at,
  NTILE(4) OVER (ORDER BY o.total) AS quartile,
  o.total / SUM(o.total) OVER (PARTITION BY o.customer_id) AS share_of_customer
FROM orders o
WINDOW w AS (PARTITION BY o.customer_id ORDER BY o.created_at);

-- Top-N per group: filter in an outer query (window results cannot go in WHERE)
SELECT * FROM (
  SELECT o.*, ROW_NUMBER() OVER (PARTITION BY customer_id ORDER BY total DESC) rn
  FROM orders o
) t WHERE rn <= 3;

-- Deduplicate: keep the latest row per email
DELETE FROM staging_customer WHERE id IN (
  SELECT id FROM (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY email ORDER BY updated_at DESC) rn
    FROM staging_customer) d WHERE rn > 1);
```

**Pitfalls.** With `ORDER BY` and no frame clause, the default frame is `RANGE BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW`, so ties are included together. Write `ROWS` explicitly for running totals.

---

## 18. Aggregate functions

| Function | Notes |
|---|---|
| `COUNT(*)` vs `COUNT(col)` | `COUNT(col)` skips NULLs; `COUNT(DISTINCT col)` counts unique values |
| `SUM`, `AVG`, `MIN`, `MAX` | Ignore NULLs; `SUM` of no rows is NULL → use `COALESCE(SUM(x),0)` |
| `GROUP_CONCAT(x ORDER BY y SEPARATOR ',')` | Truncated at `group_concat_max_len` (1024 by default!) |
| `JSON_ARRAYAGG`, `JSON_OBJECTAGG` | Build JSON results for APIs |
| `STDDEV`, `VARIANCE`, `BIT_AND/OR/XOR` | Statistics and flags |
| `ANY_VALUE(col)` | Explicitly allows a non-grouped column under ONLY_FULL_GROUP_BY |

```sql
-- Conditional aggregation (pivot) in one pass
SELECT
  DATE(created_at) AS day,
  COUNT(*) AS all_orders,
  SUM(status = 'PAID') AS paid,                         -- boolean → 1/0
  SUM(CASE WHEN status = 'CANCELLED' THEN total ELSE 0 END) AS cancelled_value
FROM orders GROUP BY day;

-- Subtotals and grand total
SELECT country, status, SUM(total), GROUPING(country), GROUPING(status)
FROM orders o JOIN customer c ON c.id = o.customer_id
GROUP BY country, status WITH ROLLUP;
```

**Pitfalls.** `SELECT COUNT(*) FROM big_table` scans an index in InnoDB; there is no stored row count, because of MVCC. For dashboards, keep a counter table or use the estimate in `information_schema.tables.table_rows`.

---

## 19. Views and materialized-view alternatives

**Views.** A stored query, run against the base tables every time. MySQL processes a view with the `MERGE` algorithm (inlined into the outer query) or `TEMPTABLE` (materialized per query, which happens with aggregates, `DISTINCT`, `UNION` and similar).

```sql
CREATE OR REPLACE
  ALGORITHM = MERGE SQL SECURITY INVOKER
VIEW v_customer_public AS
SELECT id, full_name, country FROM customer;          -- hides email (column-level security)

CREATE VIEW v_open_orders AS
SELECT * FROM orders WHERE status IN ('NEW','PAID')
WITH CHECK OPTION;                                     -- inserts/updates must satisfy the WHERE
```

Uses: an API or reporting contract decoupled from physical tables, restricted column or row access, and simplifying queries for BI tools.

**Materialized views: MySQL has none.** Alternatives:

| Approach | Freshness | How |
|---|---|---|
| Summary table + scheduled refresh | Minutes | `EVENT` scheduler or an app cron job runs `INSERT ... SELECT ... ON DUPLICATE KEY UPDATE` |
| Swap-table refresh | Atomic snapshot | Build `mv_new`, then `RENAME TABLE mv TO mv_old, mv_new TO mv` |
| Incremental via triggers | Real time | Triggers on base tables update the summary (adds write cost) |
| CDC (Debezium) → projection | Seconds | Separate read model, CQRS (topic 106) |
| HeatWave / OLAP store | Seconds | Offload analytics out of the OLTP primary |

```sql
CREATE EVENT ev_refresh_daily_sales
ON SCHEDULE EVERY 10 MINUTE DO
  INSERT INTO daily_sales (day, product_id, qty, revenue)
  SELECT DATE(o.created_at), oi.product_id, SUM(oi.quantity), SUM(oi.quantity*oi.unit_price)
  FROM orders o JOIN order_item oi ON oi.order_id = o.id
  WHERE o.created_at >= CURDATE()
  GROUP BY 1, 2
  ON DUPLICATE KEY UPDATE qty = VALUES(qty), revenue = VALUES(revenue);
```

(`VALUES()` inside `INSERT ... SELECT ... ON DUPLICATE KEY UPDATE` still works but is deprecated. A row alias is not allowed with `INSERT ... SELECT`; instead, select from a derived table with aliased columns and reference those columns.)

---

## 20. Stored procedures, functions and triggers

```sql
DELIMITER //

-- Procedure: can have IN/OUT params, run transactions, return result sets
CREATE PROCEDURE place_order(IN p_customer BIGINT, IN p_product BIGINT, IN p_qty INT,
                             OUT p_order_id BIGINT)
BEGIN
  DECLARE v_price DECIMAL(12,2);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;

  START TRANSACTION;
    SELECT price INTO v_price FROM product WHERE id = p_product FOR UPDATE;
    UPDATE product SET stock = stock - p_qty WHERE id = p_product AND stock >= p_qty;
    IF ROW_COUNT() = 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Insufficient stock';
    END IF;
    INSERT INTO orders (customer_id, total) VALUES (p_customer, v_price * p_qty);
    SET p_order_id = LAST_INSERT_ID();
    INSERT INTO order_item VALUES (p_order_id, p_product, p_qty, v_price);
  COMMIT;
END //

-- Function: returns one value, usable inside SQL
CREATE FUNCTION tax(amount DECIMAL(12,2)) RETURNS DECIMAL(12,2)
DETERMINISTIC NO SQL
RETURN ROUND(amount * 0.18, 2) //

-- Trigger: runs per row on INSERT/UPDATE/DELETE, BEFORE or AFTER
CREATE TRIGGER trg_product_audit AFTER UPDATE ON product
FOR EACH ROW
BEGIN
  IF OLD.price <> NEW.price THEN
    INSERT INTO price_history (product_id, old_price, new_price, changed_at)
    VALUES (NEW.id, OLD.price, NEW.price, NOW(6));
  END IF;
END //

DELIMITER ;

CALL place_order(1, 10, 2, @oid); SELECT @oid;
```

Java call: `CallableStatement cs = conn.prepareCall("{call place_order(?,?,?,?)}")`, or with Spring Data JPA, `@Procedure`.

**Architect's view.**

| Pros | Cons |
|---|---|
| One round trip for multi-statement logic | Business logic hidden from the Java codebase, harder to unit test, version and debug |
| Data-local processing (bulk jobs) | Vendor lock-in; scaling the DB is harder than scaling app pods |
| Security: grant `EXECUTE` only | Triggers fire invisibly and add latency to every write |

Rule of thumb: keep business rules in the Java domain layer. Use procedures for data-heavy maintenance or batch work, and triggers only for audit or denormalization when CDC is not available.

**Pitfalls.** Functions used in replication must be `DETERMINISTIC` (or set `log_bin_trust_function_creators`). Triggers do not fire on FK cascades.

---

## 21. Temporary tables

```sql
CREATE TEMPORARY TABLE tmp_vip (customer_id BIGINT PRIMARY KEY) ENGINE=InnoDB;
INSERT INTO tmp_vip SELECT customer_id FROM orders GROUP BY customer_id HAVING SUM(total) > 5000;
SELECT c.* FROM customer c JOIN tmp_vip USING (customer_id);
DROP TEMPORARY TABLE tmp_vip;
```

- Visible **only to the session** that created it. It is dropped when the session ends.
- It can shadow a permanent table of the same name.
- You cannot reference it twice in the same query (for example, a self-join).

**Internal temp tables** are different: the server creates them for `GROUP BY`, `DISTINCT`, `UNION`, derived tables and sorts. They use the `TempTable` engine in memory up to `temptable_max_ram`, then spill to disk. Watch `Created_tmp_disk_tables` in `SHOW GLOBAL STATUS`.

**Java pitfall.** With a **connection pool**, the session lives on after your request. Temp tables (and session variables) leak into the next borrower of the connection. Drop them explicitly, or prefer CTEs and derived tables.

---

## 22. JSON data types and JSON functions

**Concept.** The `JSON` type stores validated JSON in an optimized binary format with fast key lookup. Partial in-place updates are possible with `JSON_SET`, `JSON_REPLACE` and `JSON_REMOVE`.

```sql
CREATE TABLE product_attr (
  product_id BIGINT UNSIGNED PRIMARY KEY,
  attrs      JSON NOT NULL,
  -- generated column + index = indexed JSON field
  brand      VARCHAR(50) AS (attrs->>'$.brand') STORED,
  INDEX idx_brand (brand),
  -- multi-valued index on a JSON array (8.0.17+)
  INDEX idx_tags ((CAST(attrs->'$.tags' AS CHAR(30) ARRAY)))
);

INSERT INTO product_attr VALUES
 (1, '{"brand":"Logi","color":"black","tags":["wireless","office"],"dims":{"w":44,"h":3}}', DEFAULT);

SELECT attrs->'$.dims.w'          AS w_json,      -- JSON value
       attrs->>'$.color'          AS color_text   -- unquoted text
FROM product_attr WHERE brand = 'Logi';

SELECT * FROM product_attr WHERE 'wireless' MEMBER OF (attrs->'$.tags');   -- uses idx_tags
SELECT * FROM product_attr WHERE JSON_CONTAINS(attrs, '"office"', '$.tags');

UPDATE product_attr SET attrs = JSON_SET(attrs, '$.color', 'white', '$.stock', 5) WHERE product_id = 1;

-- Relational view of JSON
SELECT jt.* FROM product_attr,
JSON_TABLE(attrs, '$.tags[*]' COLUMNS (tag VARCHAR(30) PATH '$')) jt;

-- Build JSON for an API
SELECT JSON_OBJECT('id', o.id, 'items',
  (SELECT JSON_ARRAYAGG(JSON_OBJECT('sku', p.sku, 'qty', oi.quantity))
   FROM order_item oi JOIN product p ON p.id = oi.product_id WHERE oi.order_id = o.id)) AS doc
FROM orders o WHERE o.id = 1;
```

Validation: `CHECK (JSON_SCHEMA_VALID('{"type":"object","required":["brand"]}', attrs))`.

**Java.** Map with Hibernate 6: `@JdbcTypeCode(SqlTypes.JSON) private Map<String,Object> attrs;` or a record type.

**Architect's view.** JSON fits sparse or variable attributes, payload snapshots, and outbox payloads. Fields you filter, join or constrain on belong in **real columns**. Without generated-column indexes, JSON queries scan the whole table.
