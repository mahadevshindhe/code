create table inventory_stock_item (
    sku        varchar(50) primary key,
    name       varchar(200)   not null,
    unit_price numeric(19, 2) not null check (unit_price >= 0),
    available  integer        not null check (available >= 0)
);

create table inventory_reservation (
    order_id uuid primary key,
    state    varchar(20) not null
);

create table inventory_reservation_line (
    order_id uuid        not null references inventory_reservation,
    sku      varchar(50) not null references inventory_stock_item,
    quantity integer     not null check (quantity > 0),
    primary key (order_id, sku)
);

create table ordering_order (
    id          uuid primary key,
    customer_id varchar(100)   not null,
    state       varchar(20)    not null,
    total       numeric(19, 2) not null
);

create table ordering_order_line (
    order_id   uuid           not null references ordering_order,
    sku        varchar(50)    not null,
    quantity   integer        not null check (quantity > 0),
    unit_price numeric(19, 2) not null,
    primary key (order_id, sku)
);

create table ordering_order_history (
    id          uuid primary key,
    order_id    uuid         not null references ordering_order,
    state       varchar(20)  not null,
    reason      varchar(200) not null,
    occurred_at timestamptz  not null
);

create index on ordering_order_history (order_id);

insert into inventory_stock_item (sku, name, unit_price, available)
values ('KEYBOARD', 'Mechanical keyboard', 79.90, 5),
       ('MOUSE', 'Wireless mouse', 24.50, 20),
       ('MONITOR', '27-inch monitor', 249.00, 1);
