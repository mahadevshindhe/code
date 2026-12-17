# Delivery Semantics

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

Messages cross a network that can drop requests, drop responses, and leave either side crashed halfway through. Delivery semantics describe what can happen to a message under those failures:

| Guarantee | Can a message be lost? | Can it be processed twice? | How you get it |
|---|---|---|---|
| **At-most-once** | Yes | No | Send without retry; consumer commits/acks **before** processing |
| **At-least-once** | No | Yes | Producer retries until acked; consumer commits/acks **after** processing |
| **Exactly-once** (effectively-once) | No | No (in effect) | At-least-once delivery **+** deduplication / idempotent processing, or a transaction covering input position and output |

Exactly-once *delivery* over an unreliable network is impossible (the Two Generals problem: a sender can never be sure its last message arrived). What systems actually provide is exactly-once *processing*, also called **effectively-once**: duplicates may arrive but their effect is applied once.

### Where duplicates and losses come from

```
Producer ──request──► Broker ──ack──► Producer          Consumer: read → process → commit
           lost? (A)          lost? (B)                           crash here (C) or here (D)

A: request lost   → no retry = loss;            retry = fine
B: ack lost       → no retry = fine but error;  retry = DUPLICATE (unless idempotent producer)
C: commit, then crash before processing → LOSS (at-most-once)
D: process, then crash before commit    → DUPLICATE (at-least-once)
```

## 2. Why It Matters for an Architect

- **The default in practice is at-least-once:** Kafka (commit after processing), RabbitMQ (manual ack), SQS (visibility timeout) all redeliver. Every consumer that causes a side effect (charge, email, stock change) must therefore be idempotent. This is a design rule, not an optimization.
- **"Exactly-once" in a product is scoped:** Kafka's EOS covers reading from and writing to Kafka. The moment you call a payment API or write to another database, you're back to at-least-once plus your own deduplication.
- **The choice is per message type:** metrics and telemetry tolerate loss (at-most-once is cheaper); payments and orders need effectively-once.
- **Idempotency keys must be stable:** a key generated on each retry dedups nothing. It comes from the producer's message id or a business key (payment id, order id + step).

## 3. Scenario: Producer Side

[`Producer`](src/main/java/com/sysdesign/delivery/Producer.java) + [`Broker`](src/main/java/com/sysdesign/delivery/Broker.java). One network fault on the first attempt:

| Producer | Request lost | Ack lost |
|---|---|---|
| `retries=0` (at-most-once) | 0 stored, error | 1 stored, but the producer reports an error |
| `retries=3` (at-least-once) | 1 stored | **2 stored** (duplicate) |
| `retries=3` + idempotent broker | 1 stored | 1 stored |

The idempotent producer is how Kafka does it (`enable.idempotence=true`, default since 3.0): the producer gets a **producer id**, numbers every message per partition, and reuses the same number on retry; the broker drops a sequence it already has and acks it again. It also prevents reordering when several requests are in flight.

## 4. Scenario: Consumer Side

[`Consumer`](src/main/java/com/sysdesign/delivery/Consumer.java): three payments, the consumer crashes while handling the second and restarts from the committed offset.

| Strategy | Charges | Guarantee |
|---|---|---|
| `COMMIT_THEN_PROCESS` | A, C | At-most-once: B lost |
| `PROCESS_THEN_COMMIT` | A, B, B, C | At-least-once: B charged twice |
| `IDEMPOTENT` | A, B, C | Effectively-once |

The idempotent consumer records processed message ids **in the same transaction as the side effect**. If they were stored separately, a crash between "charge" and "remember id" would reintroduce the duplicate. See the H2-backed version in [Transactional Outbox](../transactional-outbox) (`ShippingConsumer`).

## 5. Techniques for Effectively-Once

| Technique | How | Notes |
|---|---|---|
| **Naturally idempotent operations** | `SET status = 'PAID'`, upsert by key, `PUT` | Best option when available; `balance = balance - 10` is not idempotent |
| **Dedup table / inbox** | `INSERT INTO processed(message_id)` + effect in one transaction; PK violation = duplicate | Keep ids for longer than the max redelivery window; purge older |
| **Conditional writes / versions** | `UPDATE … WHERE version = ?`, apply only if event version > stored version | Also handles out-of-order delivery |
| **Idempotency keys at external APIs** | Pass `Idempotency-Key` (Stripe, Adyen, most payment APIs) | Lets the provider dedup your retries |
| **Kafka transactions** | `sendOffsetsToTransaction` + output records committed atomically; consumers `read_committed` | Exactly-once for Kafka → Kafka (Kafka Streams `processing.guarantee=exactly_once_v2`) |
| **Store offsets with the output** | Write results and the consumed offset in the same DB transaction; on start, seek to the stored offset | Exactly-once into one external database |

## 6. Ordering Interacts with Delivery

At-least-once plus retries can reorder: message 1 fails and is retried after message 2 succeeded. Options: process one partition/key sequentially (Kafka per partition, single active consumer in RabbitMQ), carry a version and ignore older updates, or make operations commutative.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Guarantee | At-most-once: simple, cheap, lossy | At-least-once: no loss, needs idempotency |
| Dedup location | Broker (idempotent producer, SQS FIFO 5-minute dedup window): transparent, limited scope/window | Consumer (inbox table): end-to-end, costs a write per message |
| Kafka EOS | Transactions: exactly-once Kafka→Kafka, extra latency and complexity | At-least-once + idempotent sinks: simpler, works with any sink |
| Dedup retention | Long: catches late redeliveries, more storage | Short: cheap, duplicates after the window slip through |

## 8. Anti-patterns

- **Believing a broker's "exactly-once" covers your database or HTTP calls.**
- **Auto-commit / auto-ack** for work with side effects.
- **Generating the idempotency key at retry time** (new UUID per attempt).
- **Dedup check and side effect in separate transactions.**
- **"Check then act" dedup** (`SELECT` then `INSERT`) without a unique constraint: two concurrent duplicates both pass.
- **Non-idempotent increments** (`counter + 1`) driven by at-least-once events without a dedup key.
- **Retrying non-idempotent HTTP calls** (POST) blindly from consumers.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Kafka idempotent producer | `enable.idempotence=true`, `acks=all` (defaults in kafka-clients 3.x+) |
| Kafka transactions | `transactional.id` / `spring.kafka.producer.transaction-id-prefix`; `KafkaTemplate.executeInTransaction`; listener container with `KafkaTransactionManager`; `isolation.level=read_committed` |
| Kafka Streams | `processing.guarantee=exactly_once_v2` |
| RabbitMQ | Publisher confirms + manual ack; message id in `MessageProperties.messageId` for dedup |
| Dedup store | Table with a PK on message id (JDBC / JPA), Redis `SET key NX EX ttl` for short windows |
| Framework support | Spring Modulith event publication registry, Spring Integration `IdempotentReceiverInterceptor` + `MetadataStore`, Axon tracking tokens |
| HTTP retries | Spring Retry / Resilience4j `Retry` only for idempotent calls or with idempotency keys |

```java
// Idempotent consumer: the dedup insert and the side effect share one transaction.
@KafkaListener(topics = "payments", groupId = "ledger")
@Transactional
public void on(PaymentCaptured e) {
    int inserted = jdbc.update(
        "INSERT INTO processed_messages(id) VALUES (?) ON CONFLICT DO NOTHING", e.eventId());  // PostgreSQL
    if (inserted == 0) {
        return;                       // duplicate delivery
    }
    ledger.credit(e.accountId(), e.amount());
}
```

## 10. Design Checklist

- [ ] Guarantee chosen per message type (loss-tolerant vs must-not-lose vs must-not-duplicate)
- [ ] Producer retries on and idempotent producer enabled where supported
- [ ] Consumers commit/ack after processing
- [ ] Every side-effecting consumer idempotent: natural idempotency, inbox table or conditional write
- [ ] Stable message ids / business keys carried end-to-end
- [ ] Dedup retention longer than the maximum redelivery delay (retries, DLQ redrive, replays)
- [ ] Ordering assumptions stated; versions used where reordering matters
- [ ] External calls made with idempotency keys

## 11. Code Examples

| Class | Scenario |
|---|---|
| [`Broker`](src/main/java/com/sysdesign/delivery/Broker.java) | Log with optional idempotent-producer dedup (producer id + sequence) and a committed offset |
| [`Producer`](src/main/java/com/sysdesign/delivery/Producer.java) | Retries over a network that loses a request or an ack |
| [`Consumer`](src/main/java/com/sysdesign/delivery/Consumer.java) | Commit-then-process, process-then-commit and idempotent strategies under a crash |
| [`DeliveryDemo`](src/main/java/com/sysdesign/delivery/DeliveryDemo.java) | Prints the producer-side and consumer-side outcome tables |

### Run it

From `06-messaging-and-streaming/`:

```bash
mvn test -pl delivery-semantics
java -cp delivery-semantics/target/classes com.sysdesign.delivery.DeliveryDemo
```

---

## 12. Interview Questions

1. **Explain at-most-once, at-least-once and exactly-once.**
   At-most-once: no retries / commit before processing, may lose. At-least-once: retries / commit after processing, may duplicate. Exactly-once: effects applied once, built from at-least-once plus deduplication or atomic commit of input position and output.

2. **Is exactly-once delivery possible?**
   Not over an unreliable network in general (Two Generals). Exactly-once *processing* is achievable with idempotency or transactions that cover both the effect and the consumer position.

3. **How does Kafka's idempotent producer work?**
   Each producer gets an id and a per-partition sequence number per batch; the broker rejects or ignores sequences it has already written, so retries neither duplicate nor reorder.

4. **How do Kafka transactions give exactly-once?**
   A read-process-write cycle writes output records and the consumer offsets in one transaction; it commits or aborts atomically, and `read_committed` consumers never see aborted output. It doesn't cover external systems.

5. **How do you build an idempotent consumer?**
   Use a stable message id; insert it into a processed table with a unique constraint in the same transaction as the side effect; skip on conflict. Or make the operation naturally idempotent (upsert, set state, versioned update).

6. **Where do duplicates come from?**
   Producer retries after a lost ack, consumer crashes after processing but before committing, visibility-timeout expiry for slow consumers, rebalances, DLQ redrives and replays.

7. **Which guarantee would you choose for metrics? For payments?**
   Metrics: at-most-once or at-least-once without dedup (a lost or doubled sample barely matters). Payments: at-least-once with idempotency keys end-to-end.

8. **How long should you keep dedup records?**
   Longer than the longest possible redelivery: retry back-off, DLQ redrive, and any replay window you support. Otherwise a late duplicate is processed again.

---

## 13. References

- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 11 (Fault tolerance: exactly-once, idempotence)
- Confluent blog, *Exactly-Once Semantics Are Possible: Here's How Kafka Does It* (Neha Narkhede, 2017)
- KIP-98: *Exactly Once Delivery and Transactional Messaging*; KIP-447 (EOS v2)
- Gregor Hohpe, Bobby Woolf, *Enterprise Integration Patterns* (Idempotent Receiver, Guaranteed Delivery)
- Brandur Leach, *Implementing Stripe-like Idempotency Keys in Postgres*
- Tyler Treat, *You Cannot Have Exactly-Once Delivery* (2015)
