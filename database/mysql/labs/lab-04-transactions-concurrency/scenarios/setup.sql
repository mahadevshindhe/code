-- Fresh state for every scenario (run by run-scenario.sh before sessions A and B start).
DROP DATABASE IF EXISTS lab04;
CREATE DATABASE lab04;
CREATE TABLE lab04.account (
  id INT PRIMARY KEY, owner VARCHAR(20) NOT NULL,
  balance DECIMAL(12,2) NOT NULL, version INT NOT NULL DEFAULT 0
);
-- ids have gaps on purpose (gap-lock scenario)
INSERT INTO lab04.account (id, owner, balance) VALUES (10, 'alice', 1000), (20, 'bob', 1000), (30, 'carol', 1000);
CREATE TABLE lab04.oncall (
  doctor VARCHAR(20) PRIMARY KEY, shift_id INT NOT NULL, on_call BOOLEAN NOT NULL, KEY idx_shift (shift_id)
);
INSERT INTO lab04.oncall VALUES ('alice', 1, TRUE), ('bob', 1, TRUE);
