#!/usr/bin/env bash
# Test cases of the lab. Run traefik/setup.sh first and pass the same admin password:
#   ADMIN_PASSWORD=... ./tests/smoke.sh [--with-failures]
cd "$(dirname "$0")" && source ../../_lib/check.sh
compose="docker compose -f ../docker-compose.yml"
catalog=https://catalog.localhost:8443/api

# Real certificate verification with the local CA. The host names need no entry in the hosts file.
tls=(--cacert ../traefik/certs/ca.pem --resolve '*:8443:127.0.0.1')
# Schannel, used by curl on Windows, looks for a revocation list that a local CA does not have.
[[ $(curl --version) == *Schannel* ]] && tls+=(--ssl-no-revoke)

# hostnames <requests>: number of different replicas that answered
hostnames() { curl -s "${tls[@]}" "$catalog?n=[1-$1]" | grep '^Hostname' | sort -u | wc -l | tr -d ' '; }

$compose up -d --scale catalog=3 --wait
sleep 6
expect "P1 labelled service" 200 "$(status "${tls[@]}" "$catalog")"
expect "P2 three replicas" 3 "$(hostnames 6)"
expect "P3 redirect to HTTPS" '30[18]' "$(status -H 'Host: catalog.localhost' http://localhost:8088/api)"
expect "N1 unlabelled container" 404 "$(status "${tls[@]}" https://hidden.localhost:8443/ -k)"
expect "N2 admin without credentials" 401 "$(status "${tls[@]}" https://admin.localhost:8443/)"
if [[ -n $ADMIN_PASSWORD ]]; then
  expect "admin with credentials" 200 "$(status "${tls[@]}" -u "admin:$ADMIN_PASSWORD" https://admin.localhost:8443/)"
fi
expect "N3 TLS 1.1" 000 "$(status "${tls[@]}" --tls-max 1.1 "$catalog")"
sleep 2
expect "N4 rate exceeded" '[1-9][0-9]*' \
  "$(curl -s -o /dev/null -w '%{http_code}\n' "${tls[@]}" "$catalog?n=[1-40]" | grep -c 429)"
sleep 3
expect "exercise 2: header rule with priority" catalog-v2 \
  "$(curl -s "${tls[@]}" -H 'X-Version: 2' "$catalog" | awk '/^Name:/ { print $2 }' | tr -d '\r')"
expect "exercise 6: forwardAuth rejects" 401 "$(status "${tls[@]}" "$catalog/private")"
expect "exercise 6: identity comes from the auth service" alice "$(curl -s "${tls[@]}" "$catalog/private" \
  -H 'Authorization: Bearer lab-user-token' -H 'X-User-Id: mallory' | awk '/^X-User-Id:/ { print $2 }' | tr -d '\r')"

if [[ $1 == --with-failures ]]; then
  docker stop "$($compose ps -q catalog | head -1)" > /dev/null
  sleep 2
  expect "F1 one replica stopped" 2 "$(hostnames 6)"
  $compose stop catalog
  sleep 2
  expect "F2 the router disappears with the last container" 404 "$(status "${tls[@]}" "$catalog")"
  $compose start catalog
fi
finish
