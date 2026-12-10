# 8. Distributed Transactions: XA, Sagas and the Outbox

[← Declarative Transactions](07-declarative-transactions.md) · [Index](README.md) · [Next: Checklist & Q&A →](09-architect-checklist-and-qa.md)

## 8.1 The dual-write problem

```java
@Transactional
public void placeOrder(Order o) {
    orderRepo.save(o);                       // DB
    kafkaTemplate.send("orders", event(o));  // broker
}
```

| Failure point | Outcome |
|---------------|---------|
| Kafka send succeeds, DB commit fails | Event published for an order that **does not exist** |
| DB commit succeeds, the process crashes before the send (or the send fails) | Order exists, **no event**. Downstream never knows. |
| Sending after commit (`AFTER_COMMIT` listener) | Crash window between commit and send. Event lost. |

Two different resources cannot be written atomically without either **XA** or a **pattern that reduces the problem to one local transaction**.

## 8.2 Options

| Approach | Atomicity | Availability / coupling | Complexity | Fit |
|----------|-----------|--------------------------|-----------|-----|
| **XA / 2PC (JTA)** | Strong, immediate | Low: blocking, all participants must be up | TM log, recovery, XA drivers | One app, few XA-capable resources, one ops domain |
| **Transactional Outbox** | Atomic DB write + guaranteed (at-least-once) publish | High | Relay/CDC, idempotent consumers | **Default** for DB + broker |
| **Saga** (orchestrated or choreographed) | Eventual, with compensation | High | State machine, compensations, observability | Business processes across services |
| **Listen to yourself** (publish first, consume your own event to update the DB) | Eventual | High | Event-first mindset | Event-sourced or event-driven designs |
| **Best-effort 1PC** (commit the DB, then the broker, with ordering and retries) | Mostly, small windows | High | Low | Tolerant use cases with idempotency |
| **TCC** (Try-Confirm/Cancel) | Eventual, with reservations | Medium | High (three APIs per participant) | Reservations: inventory, seats, credit holds |

## 8.3 XA with Spring Boot (when it is justified)

Spring Boot 3+ removed built-in Atomikos and Bitronix support. Use a community starter:

```xml
<!-- Narayana -->
<dependency>
  <groupId>dev.snowdrop</groupId>
  <artifactId>narayana-spring-boot-starter</artifactId>
</dependency>
<!-- or Atomikos -->
<dependency>
  <groupId>com.atomikos</groupId>
  <artifactId>transactions-spring-boot3-starter</artifactId>
</dependency>
```

```yaml
narayana:
  log-dir: /var/lib/app/tx-object-store      # persistent volume!
  transaction-manager-id: ${HOSTNAME}        # unique and stable per instance (StatefulSet ordinal)
  default-timeout: 30
spring:
  jta:
    enabled: true
```

- Configure **XA data sources** (`PGXADataSource`, `OracleXADataSource`) wrapped by the TM's pool, plus an XA JMS connection factory.
- Spring will use `JtaTransactionManager`. Multiple EMFs and JMS then commit together.
- Hibernate needs a JTA platform (`hibernate.transaction.jta.platform`), which the starters set.
- **Test a crash between prepare and commit** and verify recovery before production.

**When XA is still a reasonable answer:**
- A monolith or modular monolith writing to **two databases** or **DB + IBM MQ/Artemis**, where regulation or the domain demands strict atomicity (banking core, payments clearing), and the ops team can run TM recovery.

**When it is not:** Kafka, cloud-native services, REST calls, cross-team services, multi-region setups, or high-throughput paths.

## 8.4 Transactional Outbox

```
┌────────────── Order Service (one local DB transaction) ──────────────┐
│  INSERT INTO orders (...)                                              │
│  INSERT INTO outbox (id, aggregate_type, aggregate_id, type, payload,  │
│                      created_at)                                       │
└───────────────────────────────┬────────────────────────────────────────┘
                                │ commit (atomic: both or neither)
                                ▼
                 ┌─────────────────────────────┐
                 │  Relay                      │
                 │  a) Polling publisher       │  SELECT … FOR UPDATE SKIP LOCKED
                 │  b) CDC (Debezium) on WAL   │  outbox event router
                 └──────────────┬──────────────┘
                                ▼
                         Kafka / broker  ──► consumers (idempotent)
```

```java
@Entity @Table(name = "outbox")
class OutboxEvent {
    @Id UUID id;                     // event id, also the consumer dedupe key
    String aggregateType;            // e.g. "Order" → topic
    String aggregateId;              // → message key (keeps per-aggregate ordering)
    String type;                     // "OrderPlaced"
    @JdbcTypeCode(SqlTypes.JSON) String payload;
    Instant createdAt;
}

@Transactional
public void placeOrder(PlaceOrder cmd) {
    Order o = orderRepo.save(Order.from(cmd));
    outboxRepo.save(OutboxEvent.of("Order", o.getId(), "OrderPlaced", toJson(o)));
}
```

Design points:
- **Delivery is at-least-once.** The relay may publish twice after a crash. Consumers must be **idempotent** (§8.6).
- **Ordering:** use the aggregate id as the partition key. A polling relay must publish in `created_at`/sequence order per aggregate.
- **Cleanup:** delete or partition published rows. Debezium can read the WAL and delete immediately.
- **CDC vs polling:** CDC gives low latency and no polling load, but adds Kafka Connect/Debezium infrastructure. Polling is simple and fine for moderate volumes.
- Libraries: Debezium Outbox Event Router, Spring Modulith event publication registry (`spring-modulith-events-jpa`), Eventuate Tram, Axon.

## 8.5 Saga pattern

A saga is a sequence of **local transactions**. Each step publishes an event or command that triggers the next. On failure, **compensating transactions** semantically undo the completed steps.

### Orchestration vs choreography

| | Orchestration | Choreography |
|---|---|---|
| Control | A central orchestrator (state machine) sends commands | Services react to each other's events |
| Visibility | Flow in one place, easier to monitor | Flow spread across services |
| Coupling | Orchestrator knows every participant | Event contracts only |
| Best for | 4+ steps, complex branching, timeouts | 2–3 steps, simple flows |
| Tools | Temporal, Camunda/Zeebe, Axon, Spring State Machine, a custom JPA state table | Kafka + outbox |

### Example: place order (orchestrated)

```
OrderSaga (state persisted in the orchestrator's DB)
 1. CreateOrder (PENDING)              ── local tx in Order svc
 2. ReserveCredit       → Customer svc   ✔ CreditReserved / ✘ CreditLimitExceeded
 3. ReserveInventory    → Inventory svc  ✔ Reserved      / ✘ OutOfStock
 4. ApproveOrder (APPROVED)

 Failure at 3 → compensations in reverse order:
    ReleaseCredit → Customer svc
    RejectOrder (REJECTED)
```

Design rules:
- **Compensations are business operations** (refund, release, cancel), not technical rollbacks. They must be idempotent and must **eventually succeed** (retry forever, or park for manual handling).
- There is no isolation. Others can see intermediate states. Countermeasures:
  - **Semantic lock:** a `PENDING` status that other operations respect.
  - **Commutative updates** where possible.
  - **Pivot transaction:** the go/no-go step after which you only retry forward, never compensate.
  - **Reread value** / version checks before acting.
- Persist saga state and use the outbox for every command and event the saga sends.
- Timeouts plus a dead-letter/parking flow for steps that never answer.
- Correlation ids in every message, and trace propagation (OpenTelemetry) through the broker.

## 8.6 Idempotent consumers (the inbox)

```java
@Transactional
@KafkaListener(topics = "orders")
public void on(OrderPlaced e, @Header("eventId") UUID eventId) {
    if (inboxRepo.existsById(eventId)) return;   // already processed
    inboxRepo.save(new ProcessedMessage(eventId, Instant.now()));
    inventory.reserve(e.orderId(), e.lines());   // same local tx as the dedupe record
}
```

- Store processed message ids **in the same local transaction** as the side effect. Back it with a primary key or unique constraint, so concurrent duplicates fail cleanly.
- Alternatively, make the operation naturally idempotent (upsert, `set status = X where status = Y`).
- Commit Kafka offsets **after** the DB commit. A failure then means redelivery, which the inbox absorbs.
- Kafka **exactly-once semantics** covers only Kafka-to-Kafka (read-process-write). It does not cover your database.

## 8.7 Decision guide

```
Do multiple resources need to change together?
├── No ─► local transaction (JpaTransactionManager). Done.
└── Yes
    ├── Same database, different schemas? ─► one DataSource, one local transaction
    ├── DB + message broker?
    │     ├── Broker is Kafka / cloud / non-XA ─► Transactional Outbox (+ idempotent consumers)
    │     └── Broker is XA (MQ/Artemis), single app, strict atomicity, ops-ready ─► JTA/XA (or outbox)
    ├── Multiple databases in one app?
    │     ├── Must be atomic and the DBs support XA ─► JTA/XA
    │     └── Can be eventual ─► outbox/events between modules
    └── Across microservices / bounded contexts?
          └── Saga (orchestrated for complex flows) + outbox + inbox. Never XA.
```

## 8.8 Architect takeaways

- **Consistency is a business decision.** Ask "what does the business do when step 3 fails?" and design compensations together with the domain experts.
- Prefer **one aggregate per transaction** and **eventual consistency between aggregates and services**.
- The outbox is the minimum requirement for reliable messaging from a database-backed service.
- Every consumer is idempotent. Every message carries an id, a correlation id and a schema version.
- Build in observability: saga dashboards, stuck-saga alerts, outbox lag metrics, DLQ monitoring.
