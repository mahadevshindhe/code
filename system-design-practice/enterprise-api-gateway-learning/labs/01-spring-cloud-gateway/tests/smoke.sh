#!/usr/bin/env bash
# Test cases of the lab against the running Compose stack.
cd "$(dirname "$0")" && source ../../_lib/check.sh
api=$GATEWAY/api/v1

expect "P1 customer" 200 "$(status "$api/customers/c-1")"
expect "P1 order" 200 "$(status "$api/orders/1001")"
expect "P2 create an order" 201 "$(status "$api/orders" -H 'Content-Type: application/json' \
  -d '{"customerId":"c-1","amount":"42.50","currency":"GBP"}')"
expect "P3 valid correlation ID is kept" demo-12345678 \
  "$(header X-Correlation-Id -H 'X-Correlation-Id: demo-12345678' "$api/orders/1001")"
expect "N1 unknown path" 404 "$(status "$api/unknown")"
expect "N2 invalid order" 400 "$(status "$api/orders" -H 'Content-Type: application/json' -d '{}')"
expect "N3 invalid correlation ID is replaced" '[0-9a-f-]{36}' \
  "$(header X-Correlation-Id -H 'X-Correlation-Id: not valid' "$api/orders/1001")"

if [[ $1 == --with-failures ]]; then
  docker compose -f ../docker-compose.yml stop order-service
  expect "F1 stopped service" 503 "$(status "$api/orders/1001")"
  expect "F1 other services keep working" 200 "$(status "$api/customers/c-1")"
  docker compose -f ../docker-compose.yml start order-service
fi
finish
