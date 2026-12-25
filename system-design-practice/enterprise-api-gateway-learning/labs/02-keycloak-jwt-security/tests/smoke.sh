#!/usr/bin/env bash
# Test cases of the lab against the running Compose stack. Needs jq.
cd "$(dirname "$0")" && source ../../_lib/check.sh
api=$GATEWAY/api/v1
alice="Authorization: Bearer $(token alice)"
carol="Authorization: Bearer $(token carol)"

expect "P1 public endpoint" 200 "$(status "$api/public/info")"
expect "P2 alice reads her record" 200 "$(status -H "$alice" "$api/customers/me")"
expect "P3 carol lists customers" 200 "$(status -H "$carol" "$api/customers")"
expect "N1 no token" 401 "$(status "$api/customers/me")"
expect "N2 altered signature" 401 "$(status -H "${alice%??????}AAAAAA" "$api/customers/me")"
expect "N5 alice lists customers" 403 "$(status -H "$alice" "$api/customers")"
expect "N6 alice reads bob's record" 404 "$(status -H "$alice" "$api/customers/c-2")"
expect "N7 the service checks tokens itself" 401 "$(docker compose -f ../docker-compose.yml exec -T customer-service \
  sh -c 'wget -S -O /dev/null http://localhost:8081/customers/me 2>&1' | awk '/HTTP\// { print $2; exit }')"

if [[ $1 == --with-failures ]]; then
  docker compose -f ../docker-compose.yml stop keycloak
  expect "F1 cached keys still validate tokens" 200 "$(status -H "$alice" "$api/customers/me")"
  docker compose -f ../docker-compose.yml start keycloak
fi
finish
