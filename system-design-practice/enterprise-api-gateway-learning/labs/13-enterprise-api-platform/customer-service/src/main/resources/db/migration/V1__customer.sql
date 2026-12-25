create table customer (
    id      text primary key,
    subject text not null unique, -- "sub" claim of the token
    name    text not null,
    email   text not null
);

-- Lab data. The subjects match the user IDs in platform/keycloak/gateway-lab-realm.json.
insert into customer (id, subject, name, email) values
    ('c-1', '11111111-1111-4111-8111-111111111111', 'Alice', 'alice@example.com'),
    ('c-2', '22222222-2222-4222-8222-222222222222', 'Bob', 'bob@example.com');
