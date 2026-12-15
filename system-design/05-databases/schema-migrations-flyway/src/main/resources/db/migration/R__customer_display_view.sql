-- Repeatable migration: re-applied whenever this file's checksum changes, after all versioned ones.
CREATE OR REPLACE VIEW customer_display AS
SELECT id, first_name || ' ' || last_name AS display_name, email
FROM customer;
