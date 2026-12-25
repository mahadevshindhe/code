# keycloak

Realm export imported at start-up: realm, clients, roles, test users, audience mapper.

`gateway-lab-realm.json` is imported at the first start. Users: `alice`, `bob` (customer) and `carol` (admin), password `<name>-lab-only`. The placeholder `${MERIDIAN_BATCH_SECRET}` is resolved from the environment. After a change, run `docker compose --profile app down -v`, because an existing realm is not overwritten.

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).
