# Deployment

How to configure, package and run the platform outside a developer laptop. Local setup is in the
[README](../../README.md).

## The image

`Dockerfile` builds in two stages:

1. **Build** (`eclipse-temurin:26-jdk-alpine`): resolve dependencies with the Maven wrapper (cached
   layer), package with `-DskipTests` (tests run in CI, where Docker is available for
   Testcontainers), then split the jar with `java -Djarmode=tools ... extract --layers --launcher`.
2. **Runtime** (`eclipse-temurin:26-jre-alpine`): copy the layers in order of how often they change
   (dependencies, loader, snapshot dependencies, application), run as the non-root user `app`.

| Setting | Why |
|---|---|
| `ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]` (exec form) | Java is PID 1 and receives SIGTERM, so graceful shutdown runs. Exit code 143 after a stop is normal |
| `-XX:MaxRAMPercentage=75` | Heap sized from the container memory limit, not the host |
| `-XX:+ExitOnOutOfMemoryError` | Crash and get restarted rather than limp on |
| `HEALTHCHECK` on `/actuator/health/readiness` | Compose (and anything else reading Docker health) waits for real readiness |

Measured locally: the image is 508 MB, and a warm start takes about 13 s.

## Configuration reference

Profiles: `dev` (laptop, Docker Compose support, simulator, ephemeral keys), `test` (Testcontainers),
`prod` (everything from the environment, JSON logs, no Swagger).

### Required in `prod`

| Variable | Example | Notes |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` | |
| `SPRING_R2DBC_URL` / `_USERNAME` / `_PASSWORD` | `r2dbc:postgresql://db:5432/commerce` | Runtime connections |
| `SPRING_FLYWAY_URL` / `_USER` / `_PASSWORD` | `jdbc:postgresql://db:5432/commerce` | Migrations at startup (JDBC) |
| `SPRING_MONGODB_URI` | `mongodb://mongo-0,mongo-1,mongo-2/commerce?replicaSet=rs0` | Must be a replica set |
| `SPRING_DATA_REDIS_URL` | `rediss://cache:6379` | |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | `kafka-0:9092,kafka-1:9092` | |
| `AUTH_JWT_PRIVATE_KEY_LOCATION` | `file:/run/secrets/jwt.key` or `base64:<PEM, base64>` | RS256 signing key. The app refuses to start without it |
| `AUTH_JWT_PUBLIC_KEY_LOCATION` | `file:/run/secrets/jwt.pub` | |
| Partner base URLs: `PAYMENT_BASE_URL`, `CARRIERS_BASE_URL`, `WAREHOUSE_BASE_URL`, `CATALOG_FEED_BASE_URL` | `https://payments.partner.example/v2` | They default to the local simulator, which is wrong in production |

### Optional

| Variable / property | Default | Notes |
|---|---|---|
| `AUTH_BOOTSTRAP_ADMIN_USERNAME` / `_PASSWORD` | unset | Creates the first admin on first start only |
| `AUTH_CORS_ALLOWED_ORIGINS` | none | Comma-separated browser origins |
| `TRACING_SAMPLING_PROBABILITY` | `0.1` | 1.0 traces everything |
| `MANAGEMENT_OTLP_METRICS_EXPORT_URL` | collector default | e.g. `http://otel-collector:4318/v1/metrics` |
| `MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT` | | `.../v1/traces` |
| `MANAGEMENT_OPENTELEMETRY_LOGGING_EXPORT_OTLP_ENDPOINT` | | `.../v1/logs` |
| `messaging.topics.partitions` / `.replicas` | 3 / 1 | **Set replicas to 3 in production** |
| `messaging.outbox.relay.poll-interval` | 200ms | |
| `messaging.outbox.retention` | 7d | Published outbox rows older than this are deleted |
| `server.forward-headers-strategy` | none | **Set to `native` or `framework` behind a proxy** (login rate limit per client IP) |
| `SIMULATOR_ENABLED` | false | Never in production |

## Production checklist

**Before the first deploy**
- [ ] JWT key pair generated, stored in the secret store, mounted as files
- [ ] Database users have least privilege; Flyway runs with a migration user if you split roles
- [ ] Kafka topics replicated (`messaging.topics.replicas=3`), partitions at least the planned instance count
- [ ] MongoDB is a replica set; indexes created ahead for large collections (`auto-index-creation` builds them at startup)
- [ ] `server.forward-headers-strategy` set if behind a load balancer
- [ ] Partner base URLs point to the real partners; `SIMULATOR_ENABLED` unset
- [ ] OTLP endpoints point to your collector; sampling set (0.1 by default)

**Orchestrator**
- [ ] Liveness `/actuator/health/liveness`, readiness `/actuator/health/readiness`, startup probe for the first 60 s
- [ ] Termination grace period above 20 s (`spring.lifecycle.timeout-per-shutdown-phase`)
- [ ] Memory limit set (the heap is 75% of it); CPU request at least 1 core per instance
- [ ] `/actuator/prometheus` is ADMIN-only: scrape over OTLP push, or expose a separate management port inside the cluster

**Alerts** (all on the provided Grafana dashboard)
- [ ] `commerce.outbox.oldest.age` over 2 minutes: Kafka unreachable or relay stuck
- [ ] `resilience4j_circuitbreaker_state{state="open"} == 1`: payment provider failing
- [ ] `r2dbc_pool_pending_connections` above 0 for long: pool too small or a slow query
- [ ] HTTP 5xx rate, and p95 latency per route
- [ ] Records on any `*.DLT` topic: a poison message needs a human

## Scaling notes

- **Stateless instances**: add more freely. The outbox relay runs on every instance and coordinates
  through `SELECT ... FOR UPDATE SKIP LOCKED`.
- **Kafka consumers per group** are capped by partitions: 3 partitions means at most 3 instances
  consume each topic in parallel. Changing the count later reshuffles keys, so plan it up front.
- **The R2DBC pool** (20 per instance) multiplied by instances must stay under Postgres
  `max_connections`.
- **Redis**: the app uses one multiplexed Lettuce connection per instance. Results are moved off
  Lettuce's I/O thread (`publishOn`), so the connection itself is rarely the limit.
- **The Stage 9 load test sized nothing**: it ran app, data stores and the load generator on one
  12-CPU laptop VM. Load-test on production-like hardware before choosing instance counts.

## Rolling out a new version

- Flyway migrations must be backward compatible with the running version (expand, then contract).
  `V5` (a nullable column) is an example of a safe change.
- Message envelopes carry `type` and are decoded by the permitted subclasses of `CommerceMessage`.
  Add fields as optional, and only remove a type after every producer has stopped sending it.
- Drain is automatic on SIGTERM. In-flight saga steps are safe: a step either committed (with its
  outbox row) or is redelivered.
