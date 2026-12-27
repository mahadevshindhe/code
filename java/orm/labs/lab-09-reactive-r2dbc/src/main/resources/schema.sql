create table if not exists stock_item (
    id       bigint generated always as identity primary key,
    sku      varchar(30) not null unique,
    quantity int         not null check (quantity >= 0),
    version  bigint      not null
);

create table if not exists reservation (
    id            bigint generated always as identity primary key,
    stock_item_id bigint not null references stock_item (id),
    quantity      int    not null check (quantity > 0)
);
