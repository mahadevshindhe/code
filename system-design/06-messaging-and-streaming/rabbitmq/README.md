# RabbitMQ

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

RabbitMQ is a message broker built on **AMQP 0-9-1**. Producers never write to a queue directly: they publish to an **exchange** with a **routing key**; **bindings** decide which queues get a copy; consumers take messages from queues and **ack** them, after which they are deleted.

```
producer ──publish(exchange, routingKey)──► [exchange] ──binding──► [queue] ──► consumer (prefetch N, ack/nack)
                                                  └────binding──► [queue] ──► consumer
                                                                     │ reject / TTL / overflow
                                                                     ▼
                                                           [dead-letter exchange] ──► [DLQ]
```

| Exchange type | Routes to queues whose binding… | Use |
|---|---|---|
| **direct** | key equals the routing key | Commands to a specific worker pool, log levels |
| **fanout** | always (key ignored) | Broadcast: cache invalidation, notifications |
| **topic** | pattern matches the routing key (`*` = one word, `#` = zero or more) | Events by category: `order.*.created`, `order.eu.#` |
| **headers** | message headers match (`x-match=all|any`) | Routing on several attributes |

| Queue type | Properties |
|---|---|
| **Classic** | Single node, fast; durable or transient |
| **Quorum** | Raft-replicated across nodes; the default for anything you can't lose (classic mirrored queues are removed in 4.0) |
| **Stream** | Append-only, replayable log inside RabbitMQ (Kafka-like consumption with offsets) |

Key per-queue arguments: `x-dead-letter-exchange`, `x-message-ttl`, `x-max-length` + `x-overflow`, `x-delivery-limit` (quorum queues), `x-single-active-consumer`.

## 2. Why It Matters for an Architect

- **Smart broker, simple consumers:** routing, retries, TTL, priorities and dead-lettering are broker configuration, not application code. Kafka is the opposite (dumb broker, smart consumers).
- **Per-message acknowledgement** fits task distribution: each job succeeds or fails on its own; one slow message doesn't block the others the way a Kafka partition does.
- **Ordering is weak:** per queue, and only with one consumer and no requeues. Competing consumers, `nack(requeue)` and redeliveries all reorder.
- **No replay:** an acked message is gone. If consumers need history, use streams or Kafka.
- **Reliability is opt-in:** durable exchanges and queues, persistent messages (`deliveryMode=2`), quorum queues, **publisher confirms** and **manual consumer acks**. Leave one out and messages can disappear.
- **Throughput:** tens of thousands of messages/s per queue. A single queue is bound to one CPU core, so scale with more queues (consistent-hash exchange, sharding).

## 3. Scenario: Direct vs Fanout

[`MiniRabbit`](src/main/java/com/sysdesign/rabbit/MiniRabbit.java): `error` goes to both `errors` and `all`; `info` only to `all`; `debug` matches nothing and is **silently dropped**. Production setups catch unroutable messages with `mandatory=true` + a returns callback, or an **alternate exchange**. The fanout exchange copies to every bound queue.

## 4. Scenario: Topic Patterns

[`TopicMatcher`](src/main/java/com/sysdesign/rabbit/TopicMatcher.java):

| Routing key | `order.*.created` | `order.eu.#` | `#.partial` |
|---|---|---|---|
| `order.eu.created` | ✓ | ✓ | |
| `order.us.created` | ✓ | | |
| `order.eu.paid` | | ✓ | |
| `order.eu.refund.partial` | | ✓ | ✓ |

Design routing keys like a hierarchy, general to specific (`<entity>.<region>.<event>`), so consumers can subscribe at any level.

## 5. Scenario: Prefetch and Connection Loss

With `basic.qos(prefetch=2)` a consumer holds at most 2 unacked messages; the other 3 stay available for other consumers. When its connection drops, its unacked messages go **back to the queue** (redelivered with `redelivered=true`).

- Prefetch too high (or unlimited): one consumer hoards messages while others idle, and a crash redelivers a big batch.
- Prefetch too low (1): fair dispatch, but a network round trip per message limits throughput.
- Typical: 10–300 depending on processing time; Spring AMQP defaults to 250.

## 6. Scenario: Retry with Back-off via DLX + TTL

RabbitMQ has no built-in delayed redelivery (apart from the delayed-message plugin), so the classic pattern is:

```
orders (exchange) ──► orders.work ──nack(requeue=false)──► orders.retry (DLX) ──► orders.wait (TTL 5s, DLX=orders)
      ▲                                                                                │ expires
      └────────────────────────────────────────────────────────────────────────────────┘
after N attempts (x-death count): consumer publishes to orders.parking ──► orders.parking-lot (for humans)
```

The demo fails three times at t = 0, 5 and 10 s, then parks the message. For exponential back-off use several wait queues (5 s, 30 s, 5 min). `nack(requeue=true)` instead redelivers **immediately**, which creates a hot loop for a message that will never succeed.

Quorum queues add `x-delivery-limit`: after N redeliveries the message is dead-lettered automatically.

## 7. Reliability Checklist in Code Terms

| Risk | Setting |
|---|---|
| Broker restart loses queue | `durable=true` queues and exchanges |
| Broker restart loses messages | persistent messages (`MessageDeliveryMode.PERSISTENT`, Spring default) |
| Node failure loses messages | quorum queues, ≥ 3 nodes |
| Publish silently lost | publisher confirms (`spring.rabbitmq.publisher-confirm-type=correlated`) and returns (`publisher-returns=true`, `mandatory`) |
| Consumer crash loses message | manual or `AUTO` ack after the listener returns (not `NONE`) |
| Poison message loops | DLX + `x-delivery-limit`, or `defaultRequeueRejected=false` |
| Unbounded backlog | `x-max-length` with `reject-publish` (backpressure to publishers) or dead-letter overflow |

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| RabbitMQ vs Kafka | RabbitMQ: routing, per-message ack, TTL, priorities, lower latency at modest volume | Kafka: replay, very high throughput, per-key order, many independent consumers |
| Classic vs quorum queue | Classic: faster, single node | Quorum: replicated (Raft), survives node loss, more disk and network |
| Prefetch | Low: fair distribution, lower throughput | High: throughput, uneven load, large redelivery on crash |
| Requeue on failure | `requeue=true`: immediate retry, hot loops, reordering | DLX: controlled delay and parking, more topology |
| Exclusive / single active consumer | Strict order, no parallelism | Competing consumers: parallelism, no order |

## 9. Anti-patterns

- **Auto-ack (`acknowledgeMode=NONE`)** for work that matters: a crash loses everything in flight.
- **No publisher confirms:** `convertAndSend` returning doesn't mean the broker has it.
- **One connection per message,** or a channel shared across threads. Use one long-lived connection per app and a channel per thread (Spring's `CachingConnectionFactory` handles this).
- **Very long queues** (millions of messages): memory pressure, slow restarts. RabbitMQ is for moving messages, not storing them. Lazy mode / streams if you must.
- **Requeue-forever loops** for poison messages.
- **Expecting order** with several consumers or retries.
- **Huge messages** instead of a claim check.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Spring | Spring AMQP: `RabbitTemplate`, `@RabbitListener`, `Declarables` / `QueueBuilder.durable(..).quorum().deadLetterExchange(..)` |
| Retries | `RetryInterceptorBuilder.stateless().maxAttempts(3).backOffOptions(..)` + `RejectAndDontRequeueRecoverer` (→ DLX); `spring.rabbitmq.listener.simple.retry.*` |
| Confirms | `CorrelationData` futures, `RabbitTemplate.setConfirmCallback`, `setReturnsCallback` |
| Broker-agnostic | Spring Cloud Stream RabbitMQ binder (`autoBindDlq`, `republishToDlq`) |
| Plain client | `com.rabbitmq:amqp-client` (`ConnectionFactory`, `Channel.basicQos`, `basicAck`) |
| Testing | Testcontainers `RabbitMQContainer`, `spring-rabbit-test` (`@RabbitListenerTest`) |
| Operations | Management UI / HTTP API, Prometheus plugin, RabbitMQ Cluster Operator for Kubernetes |

### Spring AMQP sketch

```java
@Bean
Declarables topology() {
    var work = QueueBuilder.durable("orders.work").quorum()
            .deadLetterExchange("orders.dlx").deliveryLimit(5).build();
    var dlq = QueueBuilder.durable("orders.dlq").quorum().build();
    var orders = new TopicExchange("orders");
    var dlx = new FanoutExchange("orders.dlx");
    return new Declarables(work, dlq, orders, dlx,
            BindingBuilder.bind(work).to(orders).with("order.*.created"),
            BindingBuilder.bind(dlq).to(dlx));
}

@RabbitListener(queues = "orders.work", concurrency = "4-16")
void handle(OrderCreated event) {
    shipping.prepare(event);   // throwing AmqpRejectAndDontRequeueException sends it to the DLX
}
```

## 11. Design Checklist

- [ ] Exchange types and routing-key hierarchy designed for current and future consumers
- [ ] Quorum queues for business data; durable + persistent messages
- [ ] Publisher confirms and returns (or alternate exchange) enabled
- [ ] Manual / auto-after-success acks; prefetch tuned
- [ ] DLX, delivery limit and a parking-lot queue; DLQ monitored
- [ ] Retry back-off designed (TTL wait queues or the delayed-message plugin)
- [ ] Queue length limits and overflow behaviour set
- [ ] Consumers idempotent (redelivery after connection loss is normal)

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`TopicMatcher`](src/main/java/com/sysdesign/rabbit/TopicMatcher.java) | AMQP topic routing-key matching with `*` and `#` |
| [`MiniRabbit`](src/main/java/com/sysdesign/rabbit/MiniRabbit.java) | Exchanges, bindings, queues, prefetch, ack / nack / requeue, DLX, TTL, max-length |
| [`RabbitDemo`](src/main/java/com/sysdesign/rabbit/RabbitDemo.java) | Runs all four scenarios, including delayed retry and a parking lot |

### Run it

From `06-messaging-and-streaming/`:

```bash
mvn test -pl rabbitmq
java -cp rabbitmq/target/classes com.sysdesign.rabbit.RabbitDemo
```

---

## 13. Interview Questions

1. **Explain exchanges, queues and bindings.**
   Producers publish to an exchange with a routing key; bindings (exchange → queue, with a key or pattern) decide which queues receive a copy; consumers read from queues.

2. **Direct vs topic vs fanout exchange?**
   Direct: exact key match. Topic: wildcard patterns over dot-separated keys. Fanout: every bound queue, key ignored.

3. **How do you make RabbitMQ reliable?**
   Durable quorum queues, persistent messages, publisher confirms (and returns for unroutable messages), manual acks after processing, DLX for failures, and idempotent consumers.

4. **What is prefetch and how do you tune it?**
   The maximum unacked messages per consumer. Low gives fair dispatch and small redelivery on a crash; high gives throughput. Measure, starting from tens to a few hundred.

5. **How do you implement delayed retries?**
   Dead-letter to a wait queue with a TTL whose DLX points back to the work exchange; count attempts via `x-death`; park after N. Or use the delayed-message plugin.

6. **RabbitMQ or Kafka?**
   RabbitMQ for task queues, complex routing, per-message retries and moderate throughput. Kafka for event streams, replay, very high throughput and many independent consumers.

7. **Does RabbitMQ guarantee ordering?**
   FIFO per queue for a single consumer without requeues. Multiple consumers, prefetch > 1 with failures, and requeue all reorder. Use single active consumer or a consistent-hash exchange to keep per-key order.

8. **What are quorum queues?**
   Replicated queues using Raft: a majority of nodes must confirm a write. They replace classic mirrored queues and support delivery limits for poison messages.

---

## 14. References

- RabbitMQ docs: *AMQP 0-9-1 Model Explained*, *Reliability Guide*, *Consumer Acknowledgements and Publisher Confirms*, *Dead Letter Exchanges*, *Quorum Queues*, *Streams*
- Gavin M. Roy, *RabbitMQ in Depth* (Manning)
- Spring AMQP reference documentation
- Gregor Hohpe, Bobby Woolf, *Enterprise Integration Patterns* (Message Router, Dead Letter Channel)
