# PostgreSQL Conventions

- One database and one user for each service; no cross-service access.
- Schema changes only through Flyway in the service.
- Volume at `/var/lib/postgresql`, as required by the PostgreSQL 18 image.
- Scripts in `/docker-entrypoint-initdb.d` run only with an empty volume.
- Keycloak uses its own database.

Example: [Lab 13](../../labs/13-enterprise-api-platform/platform/postgres/init.sh) creates the databases `customer`, `orders` and `payment` with separate users.
