#!/usr/bin/env bash
# Creates the files that must not be in Git: a local CA, a server certificate and the admin password.
#   ./traefik/setup.sh [admin password]
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1 # Git Bash would translate "/CN=..." into a Windows path
umask 077
mkdir -p certs

if [[ ! -f certs/ca.pem ]]; then
  openssl req -x509 -newkey rsa:2048 -nodes -days 365 -subj "/CN=Gateway Lab CA" \
    -addext "keyUsage=critical,keyCertSign,cRLSign" -keyout certs/ca-key.pem -out certs/ca.pem
fi

openssl req -newkey rsa:2048 -nodes -subj "/CN=localhost" -keyout certs/server-key.pem -out certs/server-request.pem
printf '%s\n' \
  "subjectAltName=DNS:localhost,DNS:catalog.localhost,DNS:admin.localhost,DNS:weighted.localhost,IP:127.0.0.1" \
  "extendedKeyUsage=serverAuth" > certs/server.ext
openssl x509 -req -days 90 -in certs/server-request.pem -CA certs/ca.pem -CAkey certs/ca-key.pem -CAcreateserial \
  -out certs/server.pem -extfile certs/server.ext
rm certs/server-request.pem certs/server.ext

password=${1:-$(openssl rand -hex 12)}
printf 'admin:%s\n' "$(openssl passwd -apr1 "$password")" > certs/admin.htpasswd
# Traefik does not read these files as the current user on every platform.
chmod 644 certs/server.pem certs/ca.pem

echo "Certificates created in traefik/certs. Clients can trust traefik/certs/ca.pem."
echo "User for https://admin.localhost:8443 is admin, password: $password"
