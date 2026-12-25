#!/usr/bin/env bash
# Test cases of the lab against the running Compose stack. Ranges, because buckets refill during the test.
cd "$(dirname "$0")" && source ../../_lib/check.sh
api=$GATEWAY/api/v1
compose="docker compose -f ../docker-compose.yml"

# accepted <client> <number of requests>: how many of them got 200
accepted() { curl -s -o /dev/null -w '%{http_code}\n' -H "X-Client-Id: $1" "$api/quotes?n=[1-$2]" | grep -c 200; }

$compose exec -T redis redis-cli flushall > /dev/null
expect "P1 request within the quota" 200 "$(status -H 'X-Client-Id: basic-2' "$api/quotes")"
expect "P4 premium burst" 40 "$(accepted premium-1 40)"
expect "N1 20 requests on the basic plan" '1[0-5]' "$(accepted basic-1 20)"
expect "N1 Retry-After" '[0-9]+' "$(accepted basic-1 20 > /dev/null; header Retry-After -H 'X-Client-Id: basic-1' "$api/quotes")"
expect "N4 another client is not affected" 200 "$(status -H 'X-Client-Id: basic-2' "$api/quotes")"
sleep 2
expect "P3 the bucket refills" 200 "$(status -H 'X-Client-Id: basic-1' "$api/quotes")"
expect "N3 no identity" 401 "$(status "$api/quotes")"
expect "N2 first export" 202 "$(status -X POST -H 'X-Client-Id: basic-1' "$api/exports")"
expect "N2 second export" 429 "$(status -X POST -H 'X-Client-Id: basic-1' "$api/exports")"

if [[ $1 == --with-failures ]]; then
  $compose stop redis
  expect "F1 quotes fail open" 200 "$(status -H 'X-Client-Id: basic-1' "$api/quotes")"
  expect "F2 exports fail closed" 503 "$(status -X POST -H 'X-Client-Id: basic-2' "$api/exports")"
  $compose start redis
fi
finish
