#!/usr/bin/env bash
# F2: fails if the working copy of the v1 contract breaks clients of the committed one. For CI:
#   ./tests/contract-diff.sh origin/main
set -euo pipefail
cd "$(dirname "$0")/.."
trap 'rm -f contracts/orders-v1.base.yaml' EXIT
git show "${1:-HEAD}:./contracts/orders-v1.yaml" > contracts/orders-v1.base.yaml
docker compose run --rm -T contract-diff
echo "No breaking change in orders-v1.yaml."
