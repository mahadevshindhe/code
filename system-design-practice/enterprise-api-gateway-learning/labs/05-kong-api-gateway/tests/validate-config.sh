#!/usr/bin/env bash
# For CI: checks kong.yml without starting the stack. Needs no .env file.
set -euo pipefail
cd "$(dirname "$0")/.."
export MERCHANT_A_KEY=ci-key-a MERCHANT_B_KEY=ci-key-b
docker compose run --rm --no-deps -T kong \
  sh -c 'sh /kong/scripts/render.sh > /tmp/kong.yml && kong config parse /tmp/kong.yml'
