# Message Queues

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

A message queue sits between a **producer** and a **consumer** so they don't have to be up at the same time, run at the same speed or know about each other. The producer hands a message to the broker and moves on; the broker stores it until a consumer takes it and **acknowledges** it.

Two delivery models:

| Model | Who gets a message | Typical use | Examples |
|---|---|---|---|
| **Point-to-point** (work queue) | Exactly **one** of the competing consumers | Background jobs, commands ("send this email", "resize this image") | SQS, JMS queues, RabbitMQ queue with several consumers |
| **Publish/subscribe** | **Every** subscription gets a copy | Events other services react to ("OrderPlaced") | SNS → SQS, JMS topics, Google Pub/Sub, RabbitMQ fanout, Kafka consumer groups |

Most real systems combine them: pub/sub *between* services (each service has its own subscription), point-to-point *within* a service (its instances compete for that subscription's messages).

### Queue vs log

| | Queue (RabbitMQ, SQS, ActiveMQ) | Log (Kafka, Pulsar, Kinesis) |
|---|---|---|
| After consumption | Message deleted on ack | Record kept until retention expires |
| Consumer position | Broker tracks each message (acked / unacked) | Consumer tracks one offset per partition |
| Replay | No (once acked, gone) | Yes, rewind the offset |
| Ordering | Per queue, broken by redelivery and competing consumers | Per partition, strict |
| Per-message routing, priorities, delays, TTL | Rich | Minimal |
| Throughput | 10k–100k msg/s per queue | Millions/s per cluster |

### The mechanics every queue shares

- **Ack / visibility timeout.** A received message is hidden, not deleted. If the consumer doesn't ack in time (crash, GC pause, slow call), it becomes visible again and is **redelivered**. That is why queues are at-least-once and consumers must be idempotent.
- **Dead-letter queue (DLQ).** After N failed deliveries a message is moved aside so one "poison message" can't block or burn the queue forever.
- **Backpressure.** A bounded queue pushes back on producers (block, reject, or shed load) instead of growing until memory runs out.

## 2. Why It Matters for an Architect

- **Temporal decoupling:** the order service keeps taking orders while the email service is down; the backlog drains when it comes back.
- **Load levelling:** a spike of 10k requests/s becomes a queue the workers drain at their own rate. You size workers for the *average*, not the peak, as long as the latency of the backlog is acceptable.
- **Scaling knob:** queue depth (or age of the oldest message) is the best autoscaling signal for workers. KEDA and SQS-based autoscaling use exactly this.
- **Failure isolation:** retries, DLQs and back-off live in the infrastructure instead of every caller.
- **Cost:** asynchrony moves complexity elsewhere: duplicates, reordering, eventual consistency, and harder debugging (you need correlation ids and tracing across the queue).

## 3. Scenario: Competing Consumers

[`WorkQueue`](src/main/java/com/sysdesign/queues/WorkQueue.java): six emails, two workers. Each message is delivered to exactly one worker. Add workers to drain faster; ordering across workers is lost (message 2 may finish before message 1).

## 4. Scenario: Visibility Timeout and Redelivery

Worker A receives `order-1` and crashes. For 30 s nobody else sees it. At t = 31 s worker B gets it (`receiveCount = 2`). If A was only slow, not dead, its late ack uses a stale receipt and fails, and **the work ran twice**.

Set the timeout above the p99 processing time; extend it for long jobs (SQS `ChangeMessageVisibility`, RabbitMQ has no timeout but redelivers when the channel closes).

## 5. Scenario: Poison Message and DLQ

A message that can never be processed (bad JSON, missing reference) fails on every attempt. With `maxReceives = 3` it moves to the DLQ after three deliveries. Without a DLQ it either blocks the queue (FIFO) or burns CPU forever.

Operate the DLQ: alert on depth > 0, keep the error reason with the message, and build a "redrive" tool to move fixed messages back.

## 6. Scenario: Pub/Sub Fan-out

[`PubSubTopic`](src/main/java/com/sysdesign/queues/PubSubTopic.java): `billing` and `shipping` each get a copy of every `OrderPlaced`. `analytics` subscribes later and **misses earlier events**. Queues have no history; if new consumers need the past, use a log (Kafka) or an event store.

## 7. Scenario: Backpressure with a Bounded Queue

In-process, the same ideas apply with `java.util.concurrent`: `QueuesDemo` uses an `ArrayBlockingQueue(10)` drained by three virtual-thread workers. The producer uses `offer(timeout)`, so when workers fall behind it gets `false` and must decide: retry later, return 503/429, or drop. An unbounded `LinkedBlockingQueue` hides the problem until the heap is full.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Sync call vs queue | HTTP: simple, immediate result, caller coupled to callee's availability | Queue: decoupled, absorbs spikes; eventual result, duplicates, more moving parts |
| Queue vs log | Queue: per-message ack, routing, delays, priorities | Log: replay, many independent consumers, strict per-key order, higher throughput |
| Standard vs FIFO queue | Standard: near-unlimited throughput, best-effort order, duplicates | FIFO (SQS FIFO, message groups): ordered per group, dedup window, lower throughput |
| Visibility timeout | Short: fast recovery after a crash; slow jobs get duplicated | Long: fewer duplicates; a crashed job waits longer |
| Max receives before DLQ | Low: poison messages leave quickly; transient errors dead-letter too | High: rides out outages; a poison message costs many attempts |

## 9. Anti-patterns

- **Non-idempotent consumers** on an at-least-once queue (double emails, double charges).
- **No DLQ**, or a DLQ nobody monitors.
- **Unbounded in-memory queues** in front of a slow resource.
- **Using a queue as a database:** querying, updating or deleting messages by content.
- **Huge messages:** put the payload in blob storage and send a reference (claim-check pattern). SQS caps a message at 256 KB.
- **Request/response over queues** where a plain HTTP call would do, which adds latency and correlation complexity.
- **Assuming FIFO** from a standard queue with several consumers.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| In-process queues | `ArrayBlockingQueue`, `LinkedBlockingQueue` (bounded!), `ThreadPoolExecutor` with a bounded queue and `CallerRunsPolicy` for backpressure |
| JMS (ActiveMQ Artemis, IBM MQ) | Spring `JmsTemplate`, `@JmsListener`, `DefaultMessageListenerContainer` |
| AWS SQS / SNS | Spring Cloud AWS `SqsTemplate`, `@SqsListener` (acknowledgement modes, visibility extension) |
| RabbitMQ | Spring AMQP `RabbitTemplate`, `@RabbitListener` (see [RabbitMQ](../rabbitmq)) |
| Broker-agnostic | Spring Cloud Stream (`Function`/`Consumer` beans, binder per broker), Apache Camel |
| Autoscaling on depth | KEDA scalers (SQS, RabbitMQ, Kafka lag), AWS target tracking on `ApproximateNumberOfMessagesVisible` |

## 11. Design Checklist

- [ ] Point-to-point or pub/sub chosen per message type (command vs event)
- [ ] Consumers idempotent; message id or business key used to dedup
- [ ] Visibility timeout / ack timeout above p99 processing time
- [ ] DLQ configured, monitored and with a redrive procedure
- [ ] Queue depth and oldest-message age monitored; workers autoscale on them
- [ ] Bounded queues and an explicit overload policy
- [ ] Message size limits respected (claim check for big payloads)
- [ ] Correlation id / trace context propagated in message headers

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`WorkQueue`](src/main/java/com/sysdesign/queues/WorkQueue.java) | Competing consumers, visibility timeout, ack / nack, redelivery, DLQ |
| [`PubSubTopic`](src/main/java/com/sysdesign/queues/PubSubTopic.java) | Fan-out to durable subscriptions; late subscribers miss history |
| [`QueuesDemo`](src/main/java/com/sysdesign/queues/QueuesDemo.java) | Runs all five scenarios, including virtual-thread workers on a bounded queue |

### Run it

From `06-messaging-and-streaming/`:

```bash
mvn test -pl message-queues
java -cp message-queues/target/classes com.sysdesign.queues.QueuesDemo
```

---

## 13. Interview Questions

1. **When would you put a queue between two services instead of an HTTP call?**
   When the caller doesn't need the result now, when the callee is slower, spikier or less available than the caller, or when the work should survive a crash. Keep HTTP when the user is waiting for the answer.

2. **Point-to-point vs pub/sub?**
   Point-to-point: each message processed once by one of many workers (commands, jobs). Pub/sub: every subscriber gets a copy (events). In practice: pub/sub across services, competing consumers inside a service.

3. **Why are most queues at-least-once?**
   A consumer can crash after doing the work but before acking; the broker can't tell that apart from a crash before the work, so it redelivers. Exactly-once *effects* need idempotent consumers.

4. **What is a visibility timeout and how do you choose it?**
   How long a received message stays hidden before being redelivered. Above the p99 processing time; extend it from long-running handlers; too short causes duplicates, too long delays recovery.

5. **How do you handle poison messages?**
   Count deliveries, move to a DLQ after N, alert, inspect, fix and redrive. Distinguish permanent errors (dead-letter immediately) from transient ones (retry with back-off).

6. **How do you scale consumers?**
   Add instances of the competing consumer; autoscale on depth or oldest-message age. Ordering limits it: FIFO with message groups only parallelizes across groups.

7. **Queue vs Kafka?**
   Queues delete on ack and route per message; Kafka keeps an ordered, replayable log per partition with consumer-managed offsets. Choose Kafka for event streams, replay and many consumers; a queue for task distribution with per-message retries, delays and priorities.

8. **What is backpressure?**
   Signalling the producer to slow down when the consumer can't keep up: bounded buffers that block or reject, 429 responses, reactive-streams `request(n)`. The alternative is unbounded memory growth and a crash.

---

## 14. References

- Gregor Hohpe, Bobby Woolf, *Enterprise Integration Patterns* (Competing Consumers, Dead Letter Channel, Claim Check, Idempotent Receiver)
- AWS docs, *Amazon SQS visibility timeout* and *dead-letter queues*
- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 11 (Stream Processing: messaging systems)
- Jakarta Messaging (JMS) 3.1 specification
- Spring Cloud Stream reference documentation
