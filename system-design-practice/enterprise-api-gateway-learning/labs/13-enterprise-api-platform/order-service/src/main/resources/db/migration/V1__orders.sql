create sequence order_number start 2001;

create table customer_order (
    id         text primary key default nextval('order_number')::text,
    subject    text not null, -- owner, "sub" claim of the token
    status     text not null,
    amount     numeric(12, 2) not null check (amount > 0),
    currency   char(3) not null,
    created_at timestamptz not null default now()
);

-- Lab data. The amounts of 1010 to 1012 trigger special answers of the provider stub.
insert into customer_order (id, subject, status, amount, currency) values
    ('1001', '11111111-1111-4111-8111-111111111111', 'CONFIRMED', 42.50, 'GBP'),
    ('1002', '22222222-2222-4222-8222-222222222222', 'CONFIRMED', 10.00, 'GBP'),
    ('1010', '11111111-1111-4111-8111-111111111111', 'CONFIRMED', 13.00, 'GBP'), -- declined
    ('1011', '11111111-1111-4111-8111-111111111111', 'CONFIRMED', 20.00, 'GBP'), -- timeout
    ('1012', '11111111-1111-4111-8111-111111111111', 'CONFIRMED', 50.00, 'GBP'); -- provider error
