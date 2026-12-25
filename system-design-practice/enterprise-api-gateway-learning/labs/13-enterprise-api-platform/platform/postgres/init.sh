#!/usr/bin/env bash
# Runs once, when the volume is empty: one database and one user per service.
create() {
  psql -v ON_ERROR_STOP=1 -v name="$1" -v password="$2" -U postgres <<'SQL'
create user :"name" password :'password';
create database :"name" owner :"name";
revoke all on database :"name" from public;
SQL
}
create customer "$CUSTOMER_DB_PASSWORD" &&
  create orders "$ORDERS_DB_PASSWORD" &&
  create payment "$PAYMENT_DB_PASSWORD"
