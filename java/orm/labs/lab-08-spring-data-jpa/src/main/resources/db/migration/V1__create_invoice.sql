create sequence invoice_seq start with 1 increment by 50;

create table invoice (
    id         bigint primary key,
    -- '__none__' is what the application uses when no tenant is set, so such writes must fail.
    tenant_id  varchar(50)    not null check (tenant_id <> '__none__'),
    number     varchar(30)    not null,
    amount     numeric(19, 2) not null,
    status     varchar(20)    not null,
    version    bigint         not null,
    created_at timestamp(6) with time zone not null,
    unique (tenant_id, number)
);
