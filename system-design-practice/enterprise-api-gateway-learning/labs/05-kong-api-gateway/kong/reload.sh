#!/usr/bin/env bash
# Validates a configuration and activates it without a restart. Run it on the host.
#   ./kong/reload.sh                  activates declarative-config/kong.yml
#   git checkout HEAD~1 -- declarative-config/kong.yml && ./kong/reload.sh    is the rollback
set -euo pipefail
cd "$(dirname "$0")/.."

# "sh -c" keeps Git Bash from translating the container paths.
docker compose exec -T kong sh -c 'umask 077; sh /kong/scripts/render.sh > /tmp/candidate.yml && kong config parse /tmp/candidate.yml'
docker compose exec -T kong sh -c 'cat /tmp/candidate.yml' |
  curl -sS --fail-with-body -o /dev/null -F "config=@-;type=text/yaml;filename=kong.yml" http://localhost:8001/config
echo "Configuration active."
