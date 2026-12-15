-- CONTRACT (release N+2): only after no running instance reads or writes "name" any more.
ALTER TABLE customer ALTER COLUMN first_name SET NOT NULL;
ALTER TABLE customer ALTER COLUMN last_name  SET NOT NULL;
ALTER TABLE customer DROP COLUMN name;
