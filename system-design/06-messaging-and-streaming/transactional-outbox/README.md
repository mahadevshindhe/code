# Transactional Outbox

> Status: DONE. Notes, runnable code (H2 + JDBC) and tests below.

## 1. Concept

A service often has to do two things for one business action: **change its database** and **publish an event** ("order saved" + `OrderPlaced`). The database and the broker don't share a transaction, so doing both directly (a **dual write**) can fail halfway:

| Order of operations | Failure in between | Result |
|---|---|---|
| Commit DB, then publish | Broker down / app crashes | Order exists, **event lost**: downstream never ships it |
| Publish, then commit DB | DB constraint fails / app crashes | **Ghost event** for an order that doesn't exist |
| Publish inside the DB transaction | Commit fails after publish | Same as above: the event can't be rolled back |

2PC/XA across the database and broker would fix it, but most brokers don't support it (Kafka doesn't) and it hurts availability.

**The transactional outbox:** write the event as a row in an `outbox` table **in the same local transaction** as the business change. Both commit or neither does. A separate **relay** reads the outbox and publishes to the broker, retrying until it succeeds.

```
         one ACID transaction
┌───────────────────────────────────────┐
│ INSERT INTO orders ...                │
│ INSERT INTO outbox (event_id, ...)    │──► relay (poll, or CDC tailing the WAL) ──► broker ──► consumers (dedup by event_id)
└───────────────────────────────────────┘
```

### Two ways to relay

| | Polling publisher | Transaction log tailing (CDC) |
|---|---|---|
| How | `SELECT … WHERE published_at IS NULL ORDER BY id`, publish, mark | Debezium reads outbox inserts from the WAL / binlog (Outbox Event Router SMT) |
| Latency | Poll interval (100 ms – seconds) | Near real time |
| DB load | Queries on every poll | Reads the log, no queries |
| Infra | Just the app | Kafka Connect + Debezium, logical replication enabled |
| Multiple instances | `FOR UPDATE SKIP LOCKED` or a single leader | Connector handles it |
| Cleanup | Delete published rows | Can delete right after insert (the WAL already has it) |

## 2. Why It Matters for an Architect

- **It removes a whole class of silent data inconsistencies** that otherwise surface as "the order is paid but never shipped", rare, hard to reproduce and expensive.
- **Availability:** the service keeps accepting writes while the broker is down; events queue up in its own database and drain later.
- **It's at-least-once:** the relay can publish and crash before marking. Consumers must deduplicate by `event_id` (the **inbox** pattern is the consumer-side twin).
- **Ordering:** publish in outbox `id` order and use the aggregate id as the message key, so events for one aggregate stay ordered in a Kafka partition. A relay that skips failed rows and continues breaks this.
- **It's the standard building block** for sagas, CQRS read models and service integration in microservices (Chris Richardson's *Microservices Patterns*).

## 3. Scenario: Dual Write Loses the Event

[`OrderService.placeOrderDualWrite`](src/main/java/com/sysdesign/outbox/OrderService.java): the order commits, then `broker.publish` throws. Result: 1 order in the database, 0 events. No retry can fix it later because nothing recorded that an event was owed.

## 4. Scenario: Atomic Outbox

`placeOrder` inserts the order and the outbox row with `autoCommit=false` and one `commit()`. Placing `o-1` again fails on the primary key and **both** inserts roll back: 1 order, 1 outbox row. There is never an event without its order or an order without its event.

## 5. Scenario: Broker Outage

The broker is down; three orders are still accepted (the user sees success). The relay publishes 0 and leaves 3 rows pending. When the broker returns, the next poll publishes all 3 **in order** (`o-1, o-2, o-3`). The relay stops at the first failure in a batch to keep that order. Published rows are then deleted: the outbox is a buffer, not an archive.

## 6. Scenario: Relay Crash and the Idempotent Consumer

[`OutboxRelay`](src/main/java/com/sysdesign/outbox/OutboxRelay.java) publishes `o-9`'s event and crashes before `UPDATE … SET published_at`. On restart it publishes the same row again: the broker has **two copies with the same `event_id`**. [`ShippingConsumer`](src/main/java/com/sysdesign/outbox/ShippingConsumer.java) inserts the `event_id` into `processed_events` in the same transaction as the shipment; the second copy hits the primary key, rolls back and is skipped. One shipment.

## 7. Outbox Table Design

```sql
CREATE TABLE outbox (
    id             BIGSERIAL PRIMARY KEY,         -- publish order
    event_id       UUID NOT NULL UNIQUE,          -- consumer dedup key
    aggregate_type VARCHAR(50) NOT NULL,          -- routes to a topic (Debezium: "route.by.field")
    aggregate_id   VARCHAR(36) NOT NULL,          -- message key -> partition -> per-aggregate order
    event_type     VARCHAR(50) NOT NULL,
    payload        JSONB NOT NULL,
    headers        JSONB,                         -- trace context, correlation id
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at   TIMESTAMPTZ
);
CREATE INDEX outbox_unpublished ON outbox (id) WHERE published_at IS NULL;   -- PostgreSQL partial index

-- polling relay, safe with several instances:
SELECT * FROM outbox WHERE published_at IS NULL ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED;
```

With `SKIP LOCKED` and several relays, two instances can publish different rows of the *same* aggregate in parallel and reorder them. If per-aggregate order matters, run a single active relay (leader election, ShedLock) or partition relay work by `aggregate_id` hash.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Consistency approach | Outbox: local transaction, at-least-once, needs a relay | Dual write: simple, inconsistent under failure |
| Relay | Polling: no extra infra, latency = poll interval, DB load | CDC (Debezium): low latency, no polling, more infrastructure |
| Relay instances | Single leader: simple ordering, failover delay | Many with `SKIP LOCKED`: throughput, ordering per aggregate needs care |
| Cleanup | Delete after publish: small table | Keep for N days: audit/replay, needs partitioning or purging |
| Alternative | Outbox in the service DB | Event sourcing: the event store *is* the outbox; or listen-to-yourself (publish first, update DB from your own event) |

## 9. Anti-patterns

- **Publishing from `@Transactional` methods directly,** or from `@TransactionalEventListener(AFTER_COMMIT)` without persistence. A crash after commit still loses the event.
- **Relay that skips a failing row and continues,** breaking per-aggregate order.
- **Consumers without dedup** ("the outbox guarantees exactly-once": it doesn't).
- **Outbox in a different database** from the business data: back to a dual write.
- **Never cleaning the outbox:** the polling query slows down as the table grows.
- **Huge payloads** in the outbox: send what consumers need, not the whole aggregate graph.
- **Different serialization** for outbox payloads and directly published messages, so consumers see two formats.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Outbox built into the framework | Spring Modulith Event Publication Registry (`spring-modulith-starter-jdbc`/`-jpa`, events externalized with `@Externalized`), Axon, Eventuate Tram (Chris Richardson) |
| CDC relay | Debezium + Kafka Connect with the Outbox Event Router SMT; Debezium Server / embedded engine without Kafka Connect |
| Polling relay | `@Scheduled` + `JdbcTemplate` `FOR UPDATE SKIP LOCKED`, ShedLock or Spring Integration `JdbcLockRegistry` for single-leader |
| JPA | Save the outbox entity in the same `@Transactional` method as the aggregate (same `EntityManager`, same transaction) |
| Consumer inbox | Table with PK on `event_id`; Spring Integration `IdempotentReceiverInterceptor` + `JdbcMetadataStore` |
| Testing | Testcontainers PostgreSQL + Kafka; assert "no event without row" by killing the relay between steps |

```java
@Transactional
public Order place(PlaceOrder cmd) {
    Order order = orders.save(Order.from(cmd));
    outbox.save(OutboxEvent.of("Order", order.getId(), "OrderPlaced", json(order)));   // same transaction
    return order;
}

@Scheduled(fixedDelay = 200)
@SchedulerLock(name = "outbox-relay")                                     // ShedLock: one active relay
public void relay() {
    for (OutboxEvent e : outbox.findTop100ByPublishedAtIsNullOrderByIdAsc()) {
        kafka.send("order-events", e.getAggregateId(), e.getPayload()).join();   // wait for the broker ack
        e.markPublished();
        outbox.save(e);
    }
}
```

## 11. Design Checklist

- [ ] Business change and outbox insert in one local transaction, same database
- [ ] `event_id` unique and stable; consumers dedup on it (inbox table)
- [ ] Aggregate id used as message key; relay publishes in `id` order and stops on failure
- [ ] Relay concurrency decided (single leader vs `SKIP LOCKED`) with ordering in mind
- [ ] Relay waits for broker acks before marking rows published
- [ ] Outbox cleanup job and index on unpublished rows
- [ ] Monitoring: unpublished row count and age of the oldest unpublished row
- [ ] Trace context stored in the outbox row and propagated as message headers

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`Database`](src/main/java/com/sysdesign/outbox/Database.java) | H2 schema: `orders`, `outbox`, consumer-side `processed_events` and `shipments` |
| [`OrderService`](src/main/java/com/sysdesign/outbox/OrderService.java) | Dual write vs atomic order + outbox insert (JDBC transaction) |
| [`OutboxRelay`](src/main/java/com/sysdesign/outbox/OutboxRelay.java) | Polling publisher: batch, in-order, stop on failure, crash-before-mark hook, cleanup |
| [`ShippingConsumer`](src/main/java/com/sysdesign/outbox/ShippingConsumer.java) | Idempotent receiver (inbox) using a primary-key constraint |
| [`MessageBroker`](src/main/java/com/sysdesign/outbox/MessageBroker.java) | Broker stand-in that can be switched off |
| [`OutboxDemo`](src/main/java/com/sysdesign/outbox/OutboxDemo.java) | Runs all four scenarios |

### Run it

From `06-messaging-and-streaming/` (this topic needs the H2 driver on the classpath):

```bash
mvn test -pl transactional-outbox
mvn -q dependency:build-classpath -pl transactional-outbox -Dmdep.outputFile=cp.txt
java -cp "transactional-outbox/target/classes:$(cat transactional-outbox/cp.txt)" com.sysdesign.outbox.OutboxDemo
```

On Windows use `;` instead of `:` as the classpath separator.

---

## 13. Interview Questions

1. **What is the dual-write problem?**
   Updating a database and publishing to a broker are two independent operations; a crash or failure between them leaves the systems inconsistent (lost event or ghost event).

2. **How does the transactional outbox solve it?**
   The event is inserted into an outbox table in the same local transaction as the business data; a relay later publishes it. Atomicity comes from the database, delivery from retries.

3. **Does the outbox give exactly-once delivery?**
   No: at-least-once. The relay can publish then crash before marking. Consumers dedup by event id.

4. **Polling vs CDC for the relay?**
   Polling: simple, no extra infra, adds latency and DB load. CDC (Debezium): low latency, reads the WAL, needs Kafka Connect / logical replication.

5. **How do you keep event order?**
   Publish in outbox insertion order, key messages by aggregate id, and don't let multiple relays publish the same aggregate's events concurrently; stop at the first failure instead of skipping.

6. **Why not use XA / 2PC?**
   Kafka and most cloud brokers don't support XA; 2PC blocks on coordinator failure and couples availability of the DB and broker.

7. **What is the inbox pattern?**
   The consumer stores processed message ids in a table, in the same transaction as its side effects, to make at-least-once delivery idempotent.

8. **What alternatives exist?**
   Event sourcing (the event store is the source of truth and the feed), CDC on the business tables directly (leaks internal schema), and "listen to yourself" (publish first, update your own DB from the event).

---

## 14. References

- Chris Richardson, *Microservices Patterns*, ch. 3 (Transactional outbox, Polling publisher, Transaction log tailing); microservices.io/patterns/data/transactional-outbox.html
- Debezium docs, *Outbox Event Router* and Gunnar Morling, *Reliable Microservices Data Exchange With the Outbox Pattern*
- Spring Modulith reference documentation, *Event Publication Registry*
- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 11 (Change Data Capture)
- PostgreSQL docs, `SELECT … FOR UPDATE SKIP LOCKED`
