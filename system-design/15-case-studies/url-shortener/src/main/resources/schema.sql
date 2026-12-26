-- shortcut: create-if-missing only, switch to Flyway once the schema has to change
CREATE SEQUENCE IF NOT EXISTS link_id_seq;

CREATE TABLE IF NOT EXISTS links (
    code       varchar(32) PRIMARY KEY,
    long_url   text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz,
    clicks     bigint      NOT NULL DEFAULT 0
);
