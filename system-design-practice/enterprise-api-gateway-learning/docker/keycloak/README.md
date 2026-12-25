# Keycloak Conventions

- Image and version: see [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).
- Realm files are placed in the lab, for example `labs/02-keycloak-jwt-security/keycloak/`, and are imported at start-up from `/opt/keycloak/data/import`.
- An existing realm is **not** overwritten by the import. After changing the file, delete the lab's volume with `docker compose down -v`.
- Public URL `http://localhost:8180`; containers use `http://keycloak:8080`. `KC_HOSTNAME` fixes the issuer.
- Health is served on management port 9000 inside the container.
- `start-dev` is for labs only.

Before committing an export, remove client secrets, private keys and real users.
