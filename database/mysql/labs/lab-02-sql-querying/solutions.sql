-- Lab 02 solutions. Run: docker compose exec -T mysql mysql -uroot -proot -t shop < lab-02-sql-querying/solutions.sql
DROP DATABASE IF EXISTS lab02;
CREATE DATABASE lab02;
DROP EVENT IF EXISTS shop.ev_lab02_refresh;   -- left over from a previous run (lives in shop, see 2.8)
USE shop;

-- 2.1 CRUD -----------------------------------------------------------------
CREATE TABLE lab02.inventory (sku VARCHAR(20) PRIMARY KEY, qty INT NOT NULL CHECK (qty >= 0));
INSERT INTO lab02.inventory VALUES ('A', 10), ('B', 5), ('C', 1);                       -- a

INSERT INTO lab02.inventory (sku, qty) VALUES ('A', 3), ('D', 7) AS new                -- b
ON DUPLICATE KEY UPDATE qty = inventory.qty + new.qty;

UPDATE lab02.inventory SET qty = qty - 2 WHERE sku = 'C' AND qty >= 2;                 -- c
SELECT ROW_COUNT() AS rows_changed_c;   -- 0: not enough stock. JDBC: executeUpdate() returns this count
UPDATE lab02.inventory SET qty = qty - 2 WHERE sku = 'A' AND qty >= 2;
SELECT ROW_COUNT() AS rows_changed_a;   -- 1

DELETE FROM lab02.inventory WHERE qty < 100 ORDER BY sku LIMIT 2;                      -- d (repeat until 0 rows)
SELECT * FROM lab02.inventory;

-- 2.2 Filtering and grouping -------------------------------------------------
SELECT c.country, COUNT(*) AS orders, SUM(o.total) AS revenue
FROM orders o JOIN customer c ON c.id = o.customer_id
WHERE o.created_at >= '2026-01-01' AND o.created_at < '2027-01-01'   -- sargable form of YEAR(created_at)=2026
  AND o.status <> 'CANCELLED'
GROUP BY c.country
HAVING SUM(o.total) > 1000000
ORDER BY revenue DESC;

-- 2.3 Joins ----------------------------------------------------------------
INSERT INTO customer (email, full_name, country) VALUES ('lonely@example.com', 'No Orders', 'JP')
ON DUPLICATE KEY UPDATE full_name = full_name;
SELECT c.id, c.email                                                                   -- a
FROM customer c LEFT JOIN orders o ON o.customer_id = c.id
WHERE o.id IS NULL;

SELECT c.id, COUNT(o.id) AS paid_orders                                                -- b
FROM customer c
LEFT JOIN orders o ON o.customer_id = c.id AND o.status = 'PAID'   -- filter in ON keeps zero-order customers
WHERE c.country = 'JP'
GROUP BY c.id ORDER BY paid_orders, c.id LIMIT 5;

SELECT e.id, e.name, m.name AS manager                                                 -- c
FROM employee e LEFT JOIN employee m ON m.id = e.manager_id
ORDER BY e.id LIMIT 6;

-- 2.4 Subqueries -----------------------------------------------------------
SELECT p.id, p.name, p.category_id, p.price
FROM product p
WHERE p.price > (SELECT AVG(p2.price) FROM product p2 WHERE p2.category_id = p.category_id)
ORDER BY p.id LIMIT 5;

SELECT c.id AS customer_id, t.id AS order_id, t.total
FROM customer c,
LATERAL (SELECT o.id, o.total FROM orders o WHERE o.customer_id = c.id ORDER BY o.total DESC LIMIT 2) t
WHERE c.id <= 3;

SELECT COUNT(*) AS not_in_with_null FROM customer WHERE id NOT IN (SELECT 1 UNION SELECT NULL);          -- 0!
SELECT COUNT(*) AS not_exists_safe FROM customer c WHERE NOT EXISTS (SELECT 1 FROM (SELECT 1 AS x UNION SELECT NULL) s WHERE s.x = c.id);

-- 2.5 CTEs -----------------------------------------------------------------
WITH spend AS (                                                                        -- a
  SELECT customer_id, SUM(total) AS spent
  FROM orders WHERE status IN ('PAID', 'SHIPPED') GROUP BY customer_id
), ranked AS (
  SELECT customer_id, spent, PERCENT_RANK() OVER (ORDER BY spent DESC) AS pr FROM spend
)
SELECT r.customer_id, c.email, r.spent FROM ranked r JOIN customer c ON c.id = r.customer_id
WHERE r.pr <= 0.01 ORDER BY r.spent DESC LIMIT 5;

WITH RECURSIVE org AS (                                                                -- b
  SELECT id, name, manager_id, 0 AS depth, CAST(name AS CHAR(500)) AS path FROM employee WHERE id = 2
  UNION ALL
  SELECT e.id, e.name, e.manager_id, o.depth + 1, CONCAT(o.path, ' > ', e.name)
  FROM employee e JOIN org o ON e.manager_id = o.id
)
SELECT depth, COUNT(*) AS people, MIN(path) AS sample_path FROM org GROUP BY depth ORDER BY depth;

WITH RECURSIVE days AS (                                                               -- c
  SELECT DATE '2026-11-01' AS d UNION ALL SELECT d + INTERVAL 1 DAY FROM days WHERE d < '2026-11-30'
)
SELECT d.d, COUNT(o.id) AS orders
FROM days d LEFT JOIN orders o ON o.created_at >= d.d AND o.created_at < d.d + INTERVAL 1 DAY
GROUP BY d.d ORDER BY d.d LIMIT 5;

-- 2.6 Window functions -----------------------------------------------------
SELECT id, created_at, total,
       SUM(total) OVER (ORDER BY created_at, id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running_total,
       LAG(total) OVER (ORDER BY created_at, id) AS prev_total,
       RANK() OVER (ORDER BY total DESC) AS rank_by_total
FROM orders WHERE customer_id = 42 ORDER BY created_at, id;

SELECT category_id, product_id, revenue FROM (
  SELECT p.category_id, oi.product_id, SUM(oi.quantity * oi.unit_price) AS revenue,
         ROW_NUMBER() OVER (PARTITION BY p.category_id ORDER BY SUM(oi.quantity * oi.unit_price) DESC) AS rn
  FROM order_item oi JOIN product p ON p.id = oi.product_id
  GROUP BY p.category_id, oi.product_id
) t WHERE rn <= 3 AND category_id <= 2 ORDER BY category_id, rn;

WITH daily AS (
  SELECT DATE(created_at) AS day, SUM(total) AS revenue FROM orders
  WHERE created_at >= '2026-11-01' AND created_at < '2026-12-01' GROUP BY day
)
SELECT day, revenue,
       ROUND(AVG(revenue) OVER (ORDER BY day ROWS BETWEEN 6 PRECEDING AND CURRENT ROW), 2) AS moving_avg_7
FROM daily ORDER BY day LIMIT 10;

-- 2.7 Aggregates -----------------------------------------------------------
SELECT DATE_FORMAT(created_at, '%Y-%m') AS month,
       COUNT(*) AS all_orders,
       SUM(status = 'NEW') AS new_, SUM(status = 'PAID') AS paid,
       SUM(status = 'SHIPPED') AS shipped, SUM(status = 'CANCELLED') AS cancelled
FROM orders WHERE created_at >= '2026-09-01' GROUP BY month ORDER BY month;

SELECT IF(GROUPING(c.country), 'ALL', c.country) AS country,
       IF(GROUPING(o.status), 'ALL', o.status) AS status,
       COUNT(*) AS orders
FROM orders o JOIN customer c ON c.id = o.customer_id
WHERE c.country IN ('IN', 'JP')
GROUP BY c.country, o.status WITH ROLLUP;

SET SESSION group_concat_max_len = 20;
SELECT GROUP_CONCAT(id ORDER BY id) AS truncated_silently FROM customer WHERE id <= 50;   -- cut at 20 chars, warning only
SET SESSION group_concat_max_len = 1024;

-- 2.8 Views ----------------------------------------------------------------
CREATE VIEW lab02.v_customer_public AS SELECT id, full_name, country FROM shop.customer;
SELECT * FROM lab02.v_customer_public LIMIT 3;

CREATE TABLE lab02.orders_small (PRIMARY KEY (id)) AS SELECT id, customer_id, status, total FROM shop.orders WHERE id <= 200;
CREATE VIEW lab02.v_new_orders AS SELECT * FROM lab02.orders_small WHERE status = 'NEW' WITH CHECK OPTION;
SET @new_id = (SELECT MIN(id) FROM lab02.v_new_orders);
CALL try_sql(CONCAT('UPDATE lab02.v_new_orders SET status = ''PAID'' WHERE id = ', @new_id));   -- 1369 CHECK OPTION failed

CREATE TABLE lab02.mv_daily_sales (
  day DATE NOT NULL, product_id BIGINT UNSIGNED NOT NULL, qty INT NOT NULL, revenue DECIMAL(14,2) NOT NULL,
  PRIMARY KEY (day, product_id)
);
-- refresh you can re-run (upsert from a derived table: row-alias syntax is not allowed with INSERT ... SELECT)
INSERT INTO lab02.mv_daily_sales (day, product_id, qty, revenue)
SELECT * FROM (
  SELECT DATE(o.created_at) AS d, oi.product_id AS p, SUM(oi.quantity) AS q, SUM(oi.quantity * oi.unit_price) AS r
  FROM orders o JOIN order_item oi ON oi.order_id = o.id
  WHERE o.created_at >= '2026-11-24' GROUP BY d, p
) s
ON DUPLICATE KEY UPDATE qty = s.q, revenue = s.r;
SELECT COUNT(*) AS mv_rows, SUM(revenue) AS mv_revenue FROM lab02.mv_daily_sales;

-- An event that runs the same refresh. The event scheduler is ON by default in 8.4.
CREATE EVENT shop.ev_lab02_refresh ON SCHEDULE EVERY 10 MINUTE DO
  INSERT INTO lab02.mv_daily_sales (day, product_id, qty, revenue)
  SELECT * FROM (
    SELECT DATE(o.created_at) AS d, oi.product_id AS p, SUM(oi.quantity) AS q, SUM(oi.quantity * oi.unit_price) AS r
    FROM shop.orders o JOIN shop.order_item oi ON oi.order_id = o.id
    WHERE o.created_at >= CURDATE() - INTERVAL 1 DAY GROUP BY d, p
  ) s
  ON DUPLICATE KEY UPDATE qty = s.q, revenue = s.r;
SELECT event_name, interval_value, interval_field, status FROM information_schema.events WHERE event_name = 'ev_lab02_refresh';
DROP EVENT shop.ev_lab02_refresh;   -- not needed after the lab

-- 2.9 Stored programs ------------------------------------------------------
CREATE TABLE lab02.account (PRIMARY KEY (id)) AS SELECT * FROM shop.account;
CREATE TABLE lab02.price_history (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, product_id BIGINT UNSIGNED, old_price DECIMAL(12,2),
  new_price DECIMAL(12,2), changed_at DATETIME(6) NOT NULL DEFAULT (NOW(6)));
CREATE TABLE lab02.product (PRIMARY KEY (id)) AS SELECT id, sku, price FROM shop.product WHERE id <= 10;

DELIMITER //
CREATE PROCEDURE lab02.transfer(IN p_from INT, IN p_to INT, IN p_amount DECIMAL(12,2))
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
    UPDATE lab02.account SET balance = balance - p_amount WHERE id = p_from AND balance >= p_amount;
    IF ROW_COUNT() = 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Insufficient funds or unknown account';
    END IF;
    UPDATE lab02.account SET balance = balance + p_amount WHERE id = p_to;
  COMMIT;
END //

CREATE FUNCTION lab02.with_tax(amount DECIMAL(12,2)) RETURNS DECIMAL(12,2)
DETERMINISTIC NO SQL
RETURN ROUND(amount * 1.18, 2) //

CREATE TRIGGER lab02.trg_price_history AFTER UPDATE ON lab02.product
FOR EACH ROW
BEGIN
  IF OLD.price <> NEW.price THEN
    INSERT INTO lab02.price_history (product_id, old_price, new_price) VALUES (NEW.id, OLD.price, NEW.price);
  END IF;
END //
DELIMITER ;

CALL lab02.transfer(1, 2, 100);
CALL try_sql('CALL lab02.transfer(1, 2, 999999)');   -- 1644 / 45000 from SIGNAL
SELECT * FROM lab02.account;
SELECT lab02.with_tax(100) AS with_tax;
UPDATE lab02.product SET price = price + 1 WHERE id IN (1, 2);
UPDATE lab02.product SET sku = sku WHERE id = 3;   -- no price change: no history row
SELECT product_id, old_price, new_price FROM lab02.price_history;

-- 2.10 Temporary tables ----------------------------------------------------
CREATE TEMPORARY TABLE tmp_top (customer_id BIGINT UNSIGNED PRIMARY KEY);
INSERT INTO tmp_top SELECT customer_id FROM orders GROUP BY customer_id ORDER BY SUM(total) DESC LIMIT 100;
SELECT COUNT(*) AS top_customers_in_IN FROM customer c JOIN tmp_top t ON t.customer_id = c.id WHERE c.country = 'IN';
CALL try_sql('SELECT COUNT(*) FROM tmp_top a JOIN tmp_top b ON a.customer_id = b.customer_id');   -- 1137 Can't reopen table
DROP TEMPORARY TABLE tmp_top;

-- 2.11 JSON ----------------------------------------------------------------
CREATE TABLE lab02.product_attr (PRIMARY KEY (product_id)) AS SELECT * FROM shop.product_attr;
SELECT product_id, attrs->>'$.brand' AS brand, attrs->'$.tags' AS tags
FROM lab02.product_attr
WHERE attrs->>'$.brand' = 'Logi' AND 'wireless' MEMBER OF (attrs->'$.tags') LIMIT 3;

ALTER TABLE lab02.product_attr
  ADD COLUMN brand VARCHAR(50) AS (attrs->>'$.brand') STORED,
  ADD INDEX idx_brand (brand),
  ADD INDEX idx_tags ((CAST(attrs->'$.tags' AS CHAR(30) ARRAY)));
EXPLAIN SELECT product_id FROM lab02.product_attr WHERE brand = 'Logi';                          -- key: idx_brand
EXPLAIN SELECT product_id FROM lab02.product_attr WHERE 'wireless' MEMBER OF (attrs->'$.tags');  -- key: idx_tags

SELECT pa.product_id, jt.tag
FROM lab02.product_attr pa, JSON_TABLE(pa.attrs, '$.tags[*]' COLUMNS (tag VARCHAR(30) PATH '$')) jt
WHERE pa.product_id <= 2;

SELECT JSON_PRETTY(JSON_OBJECT('id', o.id, 'status', o.status, 'total', o.total, 'items',
  (SELECT JSON_ARRAYAGG(JSON_OBJECT('sku', p.sku, 'qty', oi.quantity, 'price', oi.unit_price))
   FROM order_item oi JOIN product p ON p.id = oi.product_id WHERE oi.order_id = o.id))) AS order_doc
FROM orders o WHERE o.id = 1;
