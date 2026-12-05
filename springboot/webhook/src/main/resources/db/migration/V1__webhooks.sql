-- Inbox: the primary key IS the idempotency guarantee for inbound events.
create table inbound_event (
    event_id     varchar(200) primary key,
    event_type   varchar(200) not null,
    payload      text         not null,
    status       varchar(20)  not null,
    received_at  timestamptz  not null,
    processed_at timestamptz,
    last_error   text
);
create index ix_inbound_event_pending on inbound_event (received_at) where status = 'RECEIVED';

-- Outbox: payload is text, not jsonb, because the exact signed bytes must be re-sent on every retry.
create table outbound_event (
    id              uuid primary key,
    event_type      varchar(200) not null,
    target_url      text         not null,
    payload         text         not null,
    status          varchar(20)  not null,
    attempts        int          not null,
    next_attempt_at timestamptz  not null,
    last_status_code int,
    last_error      text,
    created_at      timestamptz  not null,
    delivered_at    timestamptz,
    version         bigint       not null
);
create index ix_outbound_event_due on outbound_event (next_attempt_at) where status = 'PENDING';

create table delivery_attempt (
    id           bigserial primary key,
    event_id     uuid        not null references outbound_event (id),
    attempt_no   int         not null,
    status_code  int,
    error        text,
    duration_ms  bigint      not null,
    attempted_at timestamptz not null
);
create index ix_delivery_attempt_event on delivery_attempt (event_id);
