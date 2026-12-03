-- Auth context: login accounts. A CUSTOMER account is linked to its customer record (1:1).

CREATE TABLE user_accounts (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username       VARCHAR(254) NOT NULL,
    password_hash  VARCHAR(255) NOT NULL,   -- DelegatingPasswordEncoder format: {bcrypt}$2a$...
    roles          VARCHAR(100) NOT NULL,   -- comma-separated, e.g. 'CUSTOMER'
    customer_id    UUID REFERENCES customers (id),
    enabled        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL,
    CONSTRAINT user_accounts_username_key UNIQUE (username),
    CONSTRAINT user_accounts_customer_key UNIQUE (customer_id)
);
