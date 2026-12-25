#!/usr/bin/env bash
# Test cases of the lab. Also passes with compose.adapter.yml: v1 clients must not notice the change.
cd "$(dirname "$0")" && source ../../_lib/check.sh
api=$GATEWAY/api
json='Content-Type: application/json'
v2_body='{"customer":{"givenName":"Ben","familyName":"Okoro"},"total":{"amount":"9.99","currency":"GBP"}}'

if [[ $1 == --retired ]]; then # after: V1_RETIRED_AT=2020-01-01T00:00:00Z docker compose --profile app up -d
  expect "N3 retired version" 410 "$(status "$api/v1/orders/1001")"
  expect "N3 migration link" '.*rel="deprecation"' "$(header Link "$api/v1/orders/1001")"
  expect "N3 v2 is unaffected" 200 "$(status "$api/v2/orders/1001")"
  finish
fi

expect "P1 v1 by URI" '.*"customerName":"Asha Rao".*' "$(curl -s "$api/v1/orders/1001")"
expect "P1 Deprecation" '@[0-9]+' "$(header Deprecation "$api/v1/orders/1001")"
expect "P2 v2 by URI" '.*"givenName":"Asha".*' "$(curl -s "$api/v2/orders/1001")"
expect "P2 no Deprecation" "" "$(header Deprecation "$api/v2/orders/1001")"
expect "P3 header selects v2" '.*"givenName":"Asha".*' "$(curl -s -H 'X-API-Version: 2' "$api/orders/1001")"
expect "P3 Vary" X-API-Version "$(header Vary -H 'X-API-Version: 2' "$api/orders/1001")"
expect "P4 default is v1" '.*"customerName".*' "$(curl -s "$api/orders/1001")"
expect "N1 unsupported version" 400 "$(status -H 'X-API-Version: 9' "$api/orders/1001")"
expect "N2 v2 body sent to v1" 400 "$(status "$api/v1/orders" -H "$json" -d "$v2_body")"
expect "v2 body sent to v2" 201 "$(status "$api/v2/orders" -H "$json" -d "$v2_body")"
finish
