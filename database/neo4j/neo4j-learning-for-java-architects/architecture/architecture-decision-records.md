# Architecture Decision Records

Lightweight ADRs (context, decision, consequences) for the main choices in this repository. Copy the format for your own projects.

---

## ADR-001: Use Neo4j for the customer relationship read model

**Status:** accepted

**Context.** Key features (recommendations, social network, fraud signals) need multi-hop, variable-depth queries over customer-order-product-friend relationships. Prototypes with recursive CTEs in PostgreSQL got slower as data and depth grew, and were hard to read and change.

**Decision.** Store the connected CRM data in Neo4j and query it with Cypher. Transactional systems of record (billing, inventory) stay relational.

**Consequences.**
- Positive: traversal latency proportional to the visited subgraph, readable queries, a flexible schema for new relationship types.
- Negative: a second database technology to run and learn; reporting needs export to the warehouse; Community lacks HA.

---

## ADR-002: Neo4j 5.26 LTS Community + Spring Boot 3.5 / SDN 7.5

**Status:** accepted

**Context.** We need versions that are stable, supported, and compatible with each other.

**Decision.** Neo4j **5.26 (LTS)** Community image `neo4j:5.26-community`. Spring Boot **3.5.x**, which manages Spring Data Neo4j **7.5.x**, Neo4j Java Driver **5.28.x** and Testcontainers **1.21.x**. Java **21 LTS**.

**Consequences.** All versions come from the Boot BOM except springdoc. Tests use the same image tag as Docker Compose. Moving to Neo4j 2025.x calendar versions and Spring Boot 4 is a planned, separate upgrade.

---

## ADR-003: Do not map FRIEND_OF as an entity field

**Status:** accepted

**Context.** SDN loads and saves the full mapped subgraph. A `Set<Customer> friends` field would recursively load friends of friends, potentially the whole network, and rewrite the relationships on every save.

**Decision.** `FRIEND_OF` is managed only through explicit Cypher (`findFriends`, `linkFriends`, network queries). `PLACED` is mapped from the `Order` side only.

**Consequences.** Customer loads are bounded and predictable. Friend operations need custom queries (an acceptable trade-off). `CustomerRepositoryIT.savingCustomerKeepsUnmappedRelationships` pins the behaviour.

---

## ADR-004: Business UUIDs, never Neo4j internal ids

**Status:** accepted

**Context.** `elementId`/`id()` values are internal, can be reused after deletion, and may change during store migration.

**Decision.** Every node has an application-assigned `id` (UUID string or business key) with a uniqueness constraint.

**Consequences.** Stable external references, and safe caching and event publishing. One extra indexed property per label.

---

## ADR-005: Idempotent schema creation at startup

**Status:** accepted (revisit when the team grows)

**Context.** Constraints must exist before data is written, in every environment including Testcontainers.

**Decision.** `SchemaInitializer` runs `CREATE ... IF NOT EXISTS` statements at boot. The same statements live in `scripts/01-schema.cypher`.

**Consequences.** Zero-setup tests and local runs. There is no version history or rollback for schema changes. Adopt `neo4j-migrations` once changes need ordering, data migrations or audit.

---

## ADR-006: Graph as a CQRS read model fed by events (target state)

**Status:** proposed

**Context.** Orders originate in the order service (PostgreSQL). Writing them to two databases synchronously creates dual-write inconsistency.

**Decision.** The order service stays the system of record. Changes flow through CDC/outbox to Kafka and are upserted into Neo4j with idempotent `MERGE`. The graph is eventually consistent (seconds).

**Consequences.** No distributed transactions, and the graph can be rebuilt. Consumers must tolerate slight staleness. In this learning repo, `POST /api/orders` writes directly to Neo4j for simplicity.

---

## ADR-007: Optimistic locking for customer updates

**Status:** accepted

**Context.** Customer profiles are edited through forms (read, think, write). Lost updates must be detected; conflicts are rare.

**Decision.** `@Version` on `Customer`. A conflict returns HTTP 409, and the client re-reads and retries.

**Consequences.** No long-held locks. Nodes created outside SDN (scripts, imports) must set `version: 0`, which the seed and import scripts do.

---

## ADR-008: Testcontainers with the production image for integration tests

**Status:** accepted

**Context.** Embedded or in-memory substitutes behave differently (Cypher version, planner, constraints).

**Decision.** Integration tests run against `neo4j:5.26-community` through Testcontainers `@ServiceConnection`. All `.cypher` files are executed in CI by `CypherScriptsIT`.

**Consequences.** High fidelity, and documentation that cannot rot. Requires Docker on CI agents; the tests are skipped (not failed) without Docker locally.
