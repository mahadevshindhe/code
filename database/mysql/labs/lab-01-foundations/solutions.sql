-- Lab 01 solutions. Run: docker compose exec -T mysql mysql -uroot -proot -t shop < lab-01-foundations/solutions.sql
DROP DATABASE IF EXISTS lab01;
CREATE DATABASE lab01;

-- 1.1 Architecture ---------------------------------------------------------
SELECT VERSION() AS version, @@default_storage_engine AS default_engine, @@max_connections AS max_connections;
SELECT engine, support, transactions FROM information_schema.engines ORDER BY engine;
SELECT id, user, host, db, command, time, state FROM information_schema.processlist;
SELECT CONNECTION_ID() AS my_thread;   -- matches one id above

-- 1.2 Metadata -------------------------------------------------------------
SELECT table_name, table_rows AS est_rows,
       ROUND(data_length / 1024 / 1024, 1)  AS data_mb,
       ROUND(index_length / 1024 / 1024, 1) AS index_mb
FROM information_schema.tables
WHERE table_schema = 'shop' AND table_type = 'BASE TABLE'
ORDER BY data_length + index_length DESC;

-- 1.3a FLOAT vs DECIMAL ----------------------------------------------------
CREATE TABLE lab01.money (id INT AUTO_INCREMENT PRIMARY KEY, f FLOAT, d DECIMAL(12,2));
INSERT INTO lab01.money (f, d)
WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 10) SELECT 0.10, 0.10 FROM s;
SELECT SUM(f) AS float_sum, SUM(d) AS decimal_sum, SUM(f) = 1 AS float_equals_1 FROM lab01.money;
-- FLOAT is binary floating point: 0.1 has no exact representation. Money is always DECIMAL.

-- 1.3b TIMESTAMP vs DATETIME -----------------------------------------------
CREATE TABLE lab01.tz (id INT PRIMARY KEY, ts TIMESTAMP, dt DATETIME);
SET time_zone = '+00:00';
INSERT INTO lab01.tz VALUES (1, '2026-12-14 10:00:00', '2026-12-14 10:00:00');
SET time_zone = '+05:30';
SELECT ts AS timestamp_shifted, dt AS datetime_unchanged FROM lab01.tz;
-- TIMESTAMP is stored as UTC and converted to the session zone; DATETIME is stored as written.
SET time_zone = '+00:00';

-- 1.3c Ordered UUID in BINARY(16) ------------------------------------------
CREATE TABLE lab01.payment (id BINARY(16) PRIMARY KEY DEFAULT (UUID_TO_BIN(UUID(), 1)), amount DECIMAL(12,2) NOT NULL);
INSERT INTO lab01.payment (amount) VALUES (10), (20);
SELECT BIN_TO_UUID(id, 1) AS uuid, LENGTH(id) AS bytes, amount FROM lab01.payment;

-- 1.4 Keys and constraints -------------------------------------------------
CREATE TABLE lab01.author (
  id    INT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  name  VARCHAR(100) NOT NULL
);
CREATE TABLE lab01.book (
  id         INT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
  isbn       CHAR(13)     NOT NULL,
  title      VARCHAR(200) NOT NULL,
  pages      INT          NOT NULL,
  author_id  INT UNSIGNED NOT NULL,
  CONSTRAINT uq_book_isbn UNIQUE (isbn),
  CONSTRAINT chk_book_pages CHECK (pages > 0),
  CONSTRAINT fk_book_author FOREIGN KEY (author_id) REFERENCES lab01.author(id) ON DELETE RESTRICT
);
INSERT INTO lab01.author (name) VALUES ('Codd');
INSERT INTO lab01.book (isbn, title, pages, author_id) VALUES ('9780000000001', 'Relational Model', 300, 1);

CALL shop.try_sql('INSERT INTO lab01.book (isbn, title, pages, author_id) VALUES (''9780000000001'', ''Dup'', 10, 1)');  -- 1062 duplicate
CALL shop.try_sql('INSERT INTO lab01.book (isbn, title, pages, author_id) VALUES (''9780000000002'', NULL, 10, 1)');    -- 1048 null
CALL shop.try_sql('INSERT INTO lab01.book (isbn, title, pages, author_id) VALUES (''9780000000003'', ''Zero'', 0, 1)'); -- 3819 check
CALL shop.try_sql('INSERT INTO lab01.book (isbn, title, pages, author_id) VALUES (''9780000000004'', ''Orphan'', 5, 99)'); -- 1452 FK child
CALL shop.try_sql('DELETE FROM lab01.author WHERE id = 1');                                                             -- 1451 FK parent

ALTER TABLE lab01.book DROP FOREIGN KEY fk_book_author;   -- same name can't be dropped and re-added in one ALTER
ALTER TABLE lab01.book ADD CONSTRAINT fk_book_author FOREIGN KEY (author_id) REFERENCES lab01.author(id) ON DELETE CASCADE;
CALL shop.try_sql('DELETE FROM lab01.author WHERE id = 1');
SELECT COUNT(*) AS books_left_after_cascade FROM lab01.book;

-- 1.5 Normalization --------------------------------------------------------
-- raw_enrollment violates 1NF (a list in one column); the teacher depends on the course, not the
-- student (a transitive dependency, so not 3NF); and the student's email repeats on every row.
CREATE TABLE lab01.raw_enrollment (id INT AUTO_INCREMENT PRIMARY KEY, student_name VARCHAR(50), student_email VARCHAR(100), courses VARCHAR(500));
INSERT INTO lab01.raw_enrollment (student_name, student_email, courses) VALUES
 ('Asha',  'asha@uni.edu',  'Math:Dr. Rao, Physics:Dr. Iyer'),
 ('Ben',   'ben@uni.edu',   'Math:Dr. Rao'),
 ('Chen',  'chen@uni.edu',  'Physics:Dr. Iyer, Chemistry:Dr. Das');

CREATE TABLE lab01.student (id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(50) NOT NULL, email VARCHAR(100) NOT NULL UNIQUE);
CREATE TABLE lab01.course  (id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(50) NOT NULL UNIQUE, teacher VARCHAR(50) NOT NULL);
CREATE TABLE lab01.enrollment (
  student_id INT NOT NULL, course_id INT NOT NULL, PRIMARY KEY (student_id, course_id),
  FOREIGN KEY (student_id) REFERENCES lab01.student(id), FOREIGN KEY (course_id) REFERENCES lab01.course(id));

-- split "a, b, c" into rows by turning it into a JSON array
CREATE VIEW lab01.v_raw_split AS
SELECT r.student_name, r.student_email,
       TRIM(SUBSTRING_INDEX(j.item, ':', 1))  AS course,
       TRIM(SUBSTRING_INDEX(j.item, ':', -1)) AS teacher
FROM lab01.raw_enrollment r,
JSON_TABLE(CONCAT('["', REPLACE(r.courses, ', ', '","'), '"]'), '$[*]' COLUMNS (item VARCHAR(100) PATH '$')) j;

INSERT INTO lab01.student (name, email) SELECT DISTINCT student_name, student_email FROM lab01.v_raw_split;
INSERT INTO lab01.course (name, teacher) SELECT DISTINCT course, teacher FROM lab01.v_raw_split;
INSERT INTO lab01.enrollment
SELECT s.id, c.id FROM lab01.v_raw_split v
JOIN lab01.student s ON s.email = v.student_email JOIN lab01.course c ON c.name = v.course;

SELECT s.name, c.name AS course, c.teacher
FROM lab01.enrollment e JOIN lab01.student s ON s.id = e.student_id JOIN lab01.course c ON c.id = e.course_id
ORDER BY s.name, c.name;

-- 1.6 Denormalization ------------------------------------------------------
-- the PK is declared inline because the lab server runs with sql_require_primary_key=ON
CREATE TABLE lab01.orders_copy (PRIMARY KEY (id)) AS SELECT id, customer_id, total FROM shop.orders WHERE id <= 1000;
ALTER TABLE lab01.orders_copy ADD COLUMN item_count INT NOT NULL DEFAULT 0;
CREATE TABLE lab01.items_copy (PRIMARY KEY (order_id, product_id)) AS SELECT * FROM shop.order_item WHERE order_id <= 1000;

UPDATE lab01.orders_copy o
JOIN (SELECT order_id, COUNT(*) c FROM lab01.items_copy GROUP BY order_id) i ON i.order_id = o.id
SET o.item_count = i.c;

-- keep it in sync: change both in one transaction
START TRANSACTION;
INSERT INTO lab01.items_copy (order_id, product_id, quantity, unit_price) VALUES (1, 999, 1, 9.99);
UPDATE lab01.orders_copy SET item_count = item_count + 1, total = total + 9.99 WHERE id = 1;
COMMIT;

-- consistency proof: must return 0 rows
SELECT o.id, o.item_count, COUNT(i.product_id) AS actual
FROM lab01.orders_copy o LEFT JOIN lab01.items_copy i ON i.order_id = o.id
GROUP BY o.id, o.item_count HAVING o.item_count <> actual;

-- 1.8 DDL commits implicitly ------------------------------------------------
CREATE TABLE lab01.tcl (id INT PRIMARY KEY, note VARCHAR(20));
START TRANSACTION;
INSERT INTO lab01.tcl VALUES (1, 'before DDL');
CREATE TABLE lab01.ddl_side_effect (id INT PRIMARY KEY);   -- implicit COMMIT happens here
ROLLBACK;
SELECT * FROM lab01.tcl;   -- row 1 survived the ROLLBACK

START TRANSACTION;
INSERT INTO lab01.tcl VALUES (2, 'kept');
SAVEPOINT sp;
INSERT INTO lab01.tcl VALUES (3, 'undone');
ROLLBACK TO SAVEPOINT sp;
COMMIT;
SELECT * FROM lab01.tcl;   -- 1 and 2, no 3

-- 1.7 Sample ER diagram (Mermaid) -------------------------------------------
-- erDiagram
--   CUSTOMER ||--o{ ORDERS : places
--   ORDERS   ||--|{ ORDER_ITEM : contains
--   PRODUCT  ||--o{ ORDER_ITEM : "appears in"
--   CATEGORY ||--o{ PRODUCT : groups
--   PRODUCT  ||--o| PRODUCT_ATTR : "has attributes"
--   EMPLOYEE |o--o{ EMPLOYEE : manages
