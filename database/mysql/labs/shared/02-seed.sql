-- Deterministic seed data generated with recursive CTEs (no external files).
-- Volumes: 10k customers, 20 categories, 1k products, 200k orders, ~400k order items.
USE shop;
SET SESSION cte_max_recursion_depth = 1000000;

INSERT INTO category (name)
WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 20)
SELECT CONCAT('Category ', n) FROM seq;

INSERT INTO customer (email, full_name, country, created_at)
WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 10000)
SELECT CONCAT('user', n, '@example.com'),
       CONCAT('User ', n),
       ELT(1 + n % 5, 'IN', 'US', 'DE', 'GB', 'JP'),
       TIMESTAMP '2026-12-01 00:00:00' - INTERVAL (n % 730) DAY
FROM seq;

INSERT INTO product (sku, name, category_id, price, stock)
WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 1000)
SELECT CONCAT('SKU-', LPAD(n, 5, '0')),
       CONCAT('Product ', n),
       1 + n % 20,
       ROUND(5 + (n * 37) % 500 + (n % 100) / 100, 2),
       (n * 13) % 300
FROM seq;

-- Orders: skewed status distribution (2% NEW, 3% CANCELLED, 15% PAID, 80% SHIPPED), spread over a year.
INSERT INTO orders (customer_id, status, created_at)
WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 200000)
SELECT 1 + (n * 7919) % 10000,
       CASE WHEN n % 100 < 2 THEN 'NEW'
            WHEN n % 100 < 5 THEN 'CANCELLED'
            WHEN n % 100 < 20 THEN 'PAID'
            ELSE 'SHIPPED' END,
       TIMESTAMP '2026-12-01 00:00:00' - INTERVAL ((n * 2654435761) % 525600) MINUTE
FROM seq;

-- 1 to 3 items per order; (k * 17) keeps product ids distinct within an order.
INSERT INTO order_item (order_id, product_id, quantity, unit_price)
SELECT o.id, p.id, 1 + (o.id + k.k) % 4, p.price
FROM orders o
JOIN (SELECT 1 AS k UNION ALL SELECT 2 UNION ALL SELECT 3) k ON k.k <= 1 + o.id % 3
JOIN product p ON p.id = 1 + (o.id * 31 + k.k * 17) % 1000;

UPDATE orders o
JOIN (SELECT order_id, SUM(quantity * unit_price) AS t FROM order_item GROUP BY order_id) s
  ON s.order_id = o.id
SET o.total = s.t;

-- Org chart: employee 1 is the CEO; everyone else reports to id DIV 5.
INSERT INTO employee (id, name, manager_id, salary)
WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 1000)
SELECT n, CONCAT('Emp ', n), IF(n = 1, NULL, GREATEST(1, n DIV 5)), 30000 + (n * 97) % 90000
FROM seq ORDER BY n;

INSERT INTO product_attr (product_id, attrs)
SELECT id,
       JSON_OBJECT('brand', ELT(1 + id % 4, 'Logi', 'Acme', 'Contoso', 'Globex'),
                   'color', ELT(1 + id % 3, 'black', 'white', 'silver'),
                   'tags',  IF(id % 2 = 0, JSON_ARRAY('wireless', 'office'), JSON_ARRAY('wired')),
                   'dims',  JSON_OBJECT('w', 10 + id % 40, 'h', 1 + id % 9))
FROM product;

INSERT INTO account VALUES (1, 'alice', 1000.00), (2, 'bob', 1000.00), (3, 'carol', 1000.00);

ANALYZE TABLE customer, product, orders, order_item;
