-- EXPAND (release N+1): add the new columns next to the old one and backfill them.
-- Old app instances still read and write "name"; new instances write both during the rollout.
-- On a big table, backfill in batches from a job instead of one UPDATE inside the migration.
ALTER TABLE customer ADD COLUMN first_name VARCHAR(100);
ALTER TABLE customer ADD COLUMN last_name  VARCHAR(100);

UPDATE customer
SET first_name = CASE WHEN LOCATE(' ', name) > 0 THEN LEFT(name, LOCATE(' ', name) - 1) ELSE name END,
    last_name  = CASE WHEN LOCATE(' ', name) > 0 THEN SUBSTRING(name, LOCATE(' ', name) + 1) ELSE '' END;
