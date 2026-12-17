# Module 06 – Messaging and Streaming

How services talk without waiting for each other: when to put a queue in between (message queues), how a distributed log works and why partitions matter (Kafka), how a routing broker works (RabbitMQ), how to design a system around events (event-driven architecture), what "exactly-once" really means (delivery semantics), and how to publish events without losing or inventing any (transactional outbox). Each topic has detailed notes (`README.md`) and runnable Java 21 examples with JUnit 5 tests.

Five topics use only the JDK and run in-memory models of the broker: an SQS-style queue with visibility timeouts and DLQs, a Kafka-style partitioned log with consumer groups, retention and compaction, an AMQP broker with exchanges, prefetch and dead-lettering, an event store with optimistic concurrency, and a lossy network for delivery guarantees. The outbox topic uses real **JDBC transactions on H2**. Each README also shows the production equivalent in Spring (Spring for Apache Kafka, Spring AMQP, Spring Modulith).

| # | Topic | What you'll be able to do | Demo class |
|---|---|---|---|
| 1 | [Message Queues](message-queues) | Choose point-to-point vs pub/sub; reason about acks, visibility timeouts, DLQs and backpressure | `com.sysdesign.queues.QueuesDemo` |
| 2 | [Apache Kafka](kafka) | Pick keys and partition counts, size consumer groups, handle rebalances, lag, replay, retention and compaction | `com.sysdesign.kafka.KafkaDemo` |
| 3 | [RabbitMQ](rabbitmq) | Design exchanges and routing keys, tune prefetch, build retry with back-off and parking lots | `com.sysdesign.rabbit.RabbitDemo` |
| 4 | [Event-Driven Architecture](event-driven-architecture) | Separate commands from events, choose choreography vs orchestration, apply event sourcing and CQRS | `com.sysdesign.eda.EdaDemo` |
| 5 | [Delivery Semantics](delivery-semantics) | Explain where losses and duplicates come from; build effectively-once with idempotency | `com.sysdesign.delivery.DeliveryDemo` |
| 6 | [Transactional Outbox](transactional-outbox) | Replace dual writes with an outbox, relay and inbox; keep events ordered | `com.sysdesign.outbox.OutboxDemo` |

**Suggested order:** 1 → 5 → 2 → 3 → 4 → 6. The general queue mechanics first, then the guarantees they give, then the two main brokers, then architecture on top, ending with the pattern that makes it reliable.

## Choosing a messaging style

```
Does the caller need the answer now? ── yes ──► synchronous call (HTTP / gRPC)
        │ no
        ▼
Is it a job for exactly one worker? ── yes ──► queue (RabbitMQ, SQS): per-message ack, retries, DLQ
        │ no, many parties care
        ▼
Do consumers need history / replay, very high volume or strict per-key order? ── yes ──► log (Kafka)
        │ no
        ▼
pub/sub (RabbitMQ fanout/topic, SNS → SQS)
```

Whatever you choose, three rules hold: **delivery is at-least-once, so consumers are idempotent**; **publishing is atomic with the state change (outbox)**; **every message carries an id and trace context**.

## Build and run

Requires JDK 21+ and Maven 3.9+. From this folder:

```bash
mvn test                                   # build all six topics and run every test
mvn test -pl kafka                         # one topic only
java -cp kafka/target/classes com.sysdesign.kafka.KafkaDemo
```

Swap in any JDK-only topic and demo class from the table above. The outbox topic needs H2 on the classpath; see its [Run it](transactional-outbox/README.md#run-it) section.

## Layout

```
06-messaging-and-streaming/
├── pom.xml                         # parent: Java 21, JUnit 5, H2 version
└── <topic>/
    ├── README.md                   # notes: concept, scenarios, trade-offs, interview Q&A
    ├── pom.xml
    └── src/
        ├── main/java/com/sysdesign/<topic>/   # broker model + a *Demo runner
        └── test/java/com/sysdesign/<topic>/   # JUnit tests for every scenario
```
