create table payment (
    id              text primary key,
    subject         text not null, -- owner, "sub" claim of the token
    idempotency_key text not null,
    request_hash    text not null,
    order_id        text not null,
    amount          numeric(12, 2) not null check (amount > 0),
    currency        char(3) not null,
    status          text not null check (status in ('PENDING', 'CAPTURED', 'DECLINED', 'FAILED')),
    in_progress     boolean not null, -- a request is waiting for the provider right now
    created_at      timestamptz not null default now(),
    updated_at      timestamptz not null default now(),
    -- This constraint, not application code, guarantees one payment per key.
    unique (subject, idempotency_key)
);

create index payment_pending on payment (updated_at) where status = 'PENDING';

create table payment_audit (
    id         bigint generated always as identity primary key,
    payment_id text not null references payment (id),
    status     text not null,
    source     text not null, -- "request" or "reconciliation"
    at         timestamptz not null default now()
);

create function reject_audit_change() returns trigger language plpgsql as $$
begin
    raise exception 'payment_audit is append-only';
end $$;

create trigger payment_audit_append_only
    before update or delete or truncate on payment_audit
    for each statement execute function reject_audit_change();
