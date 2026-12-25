#!/usr/bin/env bash
# Test cases of the lab against the running, provisioned stack.
cd "$(dirname "$0")" && source ../../_lib/check.sh
set -a && source ../.env && set +a
api=http://localhost:9080/promo/v1
admin=http://localhost:9180/apisix/admin
partner="apikey: $PARTNER_KEY"
compose="docker compose -f ../docker-compose.yml"
key="X-API-KEY: $APISIX_ADMIN_KEY"

$compose exec -T redis redis-cli flushall > /dev/null
status -X DELETE -H "$key" "$admin/routes/smoke" > /dev/null
expect "P1 create a route" 201 "$(status -X PUT -H "$key" "$admin/routes/smoke" \
  -d '{"uri":"/smoke","upstream_id":"promo-v1","plugins":{"proxy-rewrite":{"uri":"/health"}}}')"
sleep 2
expect "P1 the new route works" 200 "$(status http://localhost:9080/smoke)"
status -X DELETE -H "$key" "$admin/routes/smoke" > /dev/null

expect "P2 partner with a valid key" 200 "$(status -H "$partner" "$api/partner-offers")"
# 1,000 requests at 10%: expected 100, standard deviation about 9.5.
expect "P3 about 10% reach v2" 'yes' "$(v2=$(curl -s "$api/offers?n=[1-1000]" | grep -o '"v2"' | wc -l)
  ((v2 >= 60 && v2 <= 140)) && echo yes || echo "$v2 of 1000")"
expect "N1 no partner key" 401 "$(status "$api/partner-offers")"
expect "N2 quota exceeded" '[1-9]|1[0-5]' \
  "$(curl -s -o /dev/null -w '%{http_code}\n' -H "$partner" "$api/partner-offers?n=[1-15]" | grep -c 429)"
expect "N3 Admin API without key" 401 "$(status "$admin/routes")"
expect "N4 invalid route" 400 "$(status -X PUT -H "$key" "$admin/routes/offers" -d '{"uri":42}')"
expect "N4 the existing route is unchanged" 200 "$(status "$api/offers")"

if [[ $1 == --with-failures ]]; then
  $compose stop promo-v1b
  expect "F1 the other node answers all requests" 20 \
    "$(curl -s -o /dev/null -w '%{http_code}\n' "$api/offers?n=[1-20]" | grep -c 200)"
  $compose start promo-v1b
  $compose stop etcd
  expect "F2 routes work without etcd" 200 "$(status "$api/offers")"
  expect "F2 changes fail without etcd" '5..|000' "$(status -X PUT -H "$key" "$admin/routes/smoke" \
    -d '{"uri":"/smoke","upstream_id":"promo-v1"}')"
  $compose start etcd
fi
finish
