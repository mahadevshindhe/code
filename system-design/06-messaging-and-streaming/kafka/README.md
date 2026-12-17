# Apache Kafka

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

Kafka is a **distributed, replicated, append-only log**. Producers append records to a **topic**; a topic is split into **partitions**; each partition is an ordered log where every record has an **offset**. Consumers read by offset and the log is *kept* after reading, for as long as retention allows, so any number of consumer groups can read the same data at their own pace, and rewind.

```
topic "orders" (3 partitions, replication factor 3)

 partition 0: [0][1][2][3][4][5] ...   leader on broker 1, followers on 2, 3
 partition 1: [0][1][2][3] ...         leader on broker 2
 partition 2: [0][1][2][3][4] ...      leader on broker 3
                     ▲
      consumer group "billing": committed offset per partition
      consumer group "analytics": its own offsets, independent of billing
```

| Concept | What it means |
|---|---|
| **Key → partition** | `hash(key) % partitions`. Same key, same partition, so **order is guaranteed per key only**. |
| **Consumer group** | Members share the partitions; each partition has exactly one owner in the group. Max useful parallelism = partition count. |
| **Committed offset** | The group's progress per partition (stored in `__consumer_offsets`). After a crash or rebalance, consumption resumes from it. |
| **Lag** | Log end offset − committed offset. The main health and autoscaling metric. |
| **Replication** | Each partition has a leader and followers; the **ISR** (in-sync replicas) are those caught up. `acks=all` + `min.insync.replicas=2` means an ack survives one broker loss. |
| **Retention** | `cleanup.policy=delete`: drop segments older than `retention.ms` / beyond `retention.bytes`. |
| **Compaction** | `cleanup.policy=compact`: keep the latest record per key; a `null` value (tombstone) deletes the key. Turns a topic into a changelog / table. |
| **KRaft** | Since Kafka 3.3 (ZooKeeper removed in 4.0) metadata is managed by a Raft quorum of controllers. |

## 2. Why It Matters for an Architect

- **One stream, many consumers.** Billing, search indexing, analytics and fraud detection each read `orders` independently, without the producer knowing them. Adding a consumer costs the producer nothing.
- **Replay** makes Kafka a source for rebuilding read models, backfilling a new service, or reprocessing after a bug fix.
- **Partition count is a long-term decision:** it caps consumer parallelism, and increasing it later remaps keys and breaks per-key ordering across the change.
- **Key choice is a correctness decision:** everything that must be ordered relative to each other needs the same key (e.g. `orderId`, or `accountId` for balance changes). Hot keys create hot partitions.
- **Durability is configuration:** `acks`, `min.insync.replicas`, `unclean.leader.election.enable` and replication factor decide whether an acknowledged write can be lost.
- **It is not a queue:** no per-message ack, no per-message delay or priority, and one slow or poisoned record blocks its partition unless you handle it.

## 3. Scenario: Ordering per Key

[`Topic`](src/main/java/com/sysdesign/kafka/Topic.java): `created → paid → shipped` for three orders. Each order's events land in one partition with consecutive offsets, so a consumer sees them in order. Across partitions there is **no** global order. If you need a total order you need one partition, and you give up parallelism.

Null keys are spread over partitions (the "sticky" partitioner fills a batch per partition), which gives the best balance and no ordering.

## 4. Scenario: Consumer Group Scaling

[`ConsumerGroup`](src/main/java/com/sysdesign/kafka/ConsumerGroup.java) with 6 partitions: 1, 2, 3 and 6 consumers split the partitions; consumers 7 and 8 get nothing. Plan partitions for **peak consumer parallelism** (a common rule of thumb: target throughput ÷ per-consumer throughput, rounded up with headroom).

Rebalancing strategies: **eager** (everyone stops, all partitions are revoked, as in the demo) vs **cooperative incremental** (`CooperativeStickyAssignor`, and the new KIP-848 consumer protocol in Kafka 4.0) which moves only the partitions that must move. Static membership (`group.instance.id`) avoids rebalances on rolling restarts.

## 5. Scenario: Crash Before Commit

`c1` polls `pay#0, pay#2`, processes them, crashes before `commitSync()`. After the rebalance `c2` owns both partitions and resumes from the last commit, so it gets `pay#0, pay#2` again. This is Kafka's default **at-least-once** behaviour. With `enable.auto.commit=true` you can also *lose* records (offsets committed on a timer before processing finished). See [Delivery Semantics](../delivery-semantics).

## 6. Scenario: Lag and Replay

Lag 10 → consume and commit → lag 0 → `kafka-consumer-groups --reset-offsets --to-earliest` → lag 10 again. Replay is how you fix a consumer bug ("reprocess yesterday"), bootstrap a new projection, or migrate a downstream store. Replayed consumers must be idempotent.

Alert on lag that **grows**, not just on a threshold; Burrow and the `records-lag-max` consumer metric are the usual tools.

## 7. Scenario: Retention vs Compaction

[`PartitionLog`](src/main/java/com/sysdesign/kafka/PartitionLog.java):

- **Retention** (`retention.ms=7d`): records older than 7 days disappear; the log start offset moves forward but surviving records keep their offsets. A consumer whose committed offset is below the log start has **lost data** and jumps forward (`auto.offset.reset`).
- **Compaction:** `user-1 → Ann, user-2 → Bob, user-1 → Anna, user-2 → null` compacts to `user-1 → Anna`. A new consumer reading the compacted topic rebuilds the current state of every key. Kafka Streams uses this for its state-store changelogs; Debezium for CDC topics.

## 8. Scenario: Adding Partitions

With `hash % 3` vs `hash % 4`, most keys move partition. Records written before the change are in the old partition, records after in the new one, so a consumer may see them out of order. Kafka never moves existing data. Size partitions up front (over-partitioning is cheap up to a few thousand per broker), or migrate to a new topic.

## 9. Producer and Broker Settings That Matter

| Setting | Recommended for business data | Why |
|---|---|---|
| `acks` | `all` | Leader waits for all in-sync replicas |
| `min.insync.replicas` | `2` (with replication factor 3) | `acks=all` fails fast instead of writing to a single copy |
| `enable.idempotence` | `true` (default since 3.0) | Retries can't create duplicates or reorder within a partition |
| `retries` / `delivery.timeout.ms` | default (max / 120 s) | Rides out leader elections |
| `linger.ms`, `batch.size`, `compression.type` | 5–20 ms, 64 KB+, `zstd` or `lz4` | Throughput: fewer, larger, compressed requests |
| `unclean.leader.election.enable` | `false` | An out-of-sync replica never becomes leader (no silent data loss) |
| Consumer `enable.auto.commit` | `false` for at-least-once processing | Commit after processing, not on a timer |
| Consumer `isolation.level` | `read_committed` with transactions | Skip aborted transactional writes |

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Partition count | Few: less overhead, limited parallelism | Many: parallelism, more open files, longer failover, more rebalancing |
| Key | Entity id: per-entity order, risk of hot keys | Null / random: even load, no order |
| `acks` | `1`: lower latency, loses data if the leader dies before replication | `all`: durable, a few ms slower |
| Retention | Short: cheap disk, limited replay | Long / tiered storage: replay months of history, more storage |
| Kafka vs RabbitMQ | Kafka: log, replay, throughput, per-partition order | RabbitMQ: routing, per-message ack, priorities, delays, simpler ops at small scale |
| Commit timing | Before processing: no duplicates, may lose | After processing: no loss, may duplicate |

## 11. Anti-patterns

- **Too few partitions** for future consumers, then a painful repartition.
- **Expecting global ordering** across partitions.
- **Auto-commit** with asynchronous or batched processing (offsets committed for records not yet processed).
- **Slow processing inside the poll loop** beyond `max.poll.interval.ms`: the consumer is kicked out, rebalances churn, records repeat.
- **Blocking a partition on one poison record:** add a retry topic / DLT instead of infinite retry.
- **Huge messages** (default max 1 MB): use a claim check.
- **Kafka as a database** with arbitrary queries. Project into a real store.
- **Hot keys** (one tenant, one popular product) overloading one partition.

## 12. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Plain client | `kafka-clients`: `KafkaProducer`, `KafkaConsumer` (one consumer per thread; not thread-safe) |
| Spring | Spring for Apache Kafka: `KafkaTemplate`, `@KafkaListener`, `ConcurrentKafkaListenerContainerFactory` (concurrency ≤ partitions), `AckMode.RECORD`/`BATCH`/`MANUAL` |
| Errors | `DefaultErrorHandler` with `FixedBackOff`/`ExponentialBackOff` + `DeadLetterPublishingRecoverer`; `@RetryableTopic` for non-blocking retry topics |
| Serialization | Avro / Protobuf / JSON Schema with Confluent or Apicurio Schema Registry; `ErrorHandlingDeserializer` for poison payloads |
| Stream processing | Kafka Streams (`KStream`, `KTable`, state stores, exactly-once v2), Spring Cloud Stream Kafka Streams binder, Apache Flink |
| Connectors / CDC | Kafka Connect, Debezium |
| Testing | `spring-kafka-test` `@EmbeddedKafka`, Testcontainers `KafkaContainer` (KRaft) |
| Operations | Strimzi (Kubernetes), Confluent Cloud, Amazon MSK, Cruise Control (rebalancing), Burrow / Micrometer for lag |

## 13. Design Checklist

- [ ] Partition key chosen for the ordering the business needs; hot keys assessed
- [ ] Partition count sized for peak consumer parallelism plus headroom
- [ ] Replication factor 3, `min.insync.replicas=2`, `acks=all`, idempotent producer
- [ ] Commit after processing; consumers idempotent
- [ ] Retry topics and a DLT for poison records
- [ ] Schemas in a registry with a compatibility mode (BACKWARD by default)
- [ ] Retention / compaction set per topic; replay needs documented
- [ ] Consumer lag monitored and used for autoscaling

## 14. Code Examples

| Class | Scenario |
|---|---|
| [`PartitionLog`](src/main/java/com/sysdesign/kafka/PartitionLog.java) | Append-only log with offsets; time retention; compaction with tombstones |
| [`Topic`](src/main/java/com/sysdesign/kafka/Topic.java) | Key-hash partitioner, round-robin for null keys |
| [`ConsumerGroup`](src/main/java/com/sysdesign/kafka/ConsumerGroup.java) | Range assignment, eager rebalance, committed offsets, redelivery, lag, replay |
| [`KafkaDemo`](src/main/java/com/sysdesign/kafka/KafkaDemo.java) | Runs all six scenarios |

### Run it

From `06-messaging-and-streaming/`:

```bash
mvn test -pl kafka
java -cp kafka/target/classes com.sysdesign.kafka.KafkaDemo
```

### The same with Spring for Apache Kafka

```java
@Bean
NewTopic orders() {
    return TopicBuilder.name("orders").partitions(12).replicas(3)
            .config(TopicConfig.MIN_IN_SYNC_REPLICAS_CONFIG, "2").build();
}

// producer: key = orderId so one order's events stay ordered
kafkaTemplate.send("orders", order.id(), new OrderPlaced(order.id(), order.total()));

// consumer: concurrency <= partitions; offsets committed after the listener returns
@KafkaListener(topics = "orders", groupId = "billing", concurrency = "6")
void on(OrderPlaced event) {
    billing.charge(event);           // must be idempotent: redelivery after a rebalance is normal
}

@Bean
DefaultErrorHandler errorHandler(KafkaTemplate<Object, Object> template) {
    return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template),   // -> orders.DLT
            new ExponentialBackOff(1_000, 2.0));
}
```

---

## 15. Interview Questions

1. **How does Kafka guarantee ordering?**
   Only within a partition. Records with the same key go to the same partition, so per-key order holds as long as the partition count doesn't change and the producer is idempotent (or `max.in.flight.requests.per.connection=1`).

2. **What limits consumer parallelism?**
   The partition count: each partition is owned by one consumer in a group. Extra consumers sit idle.

3. **What happens when a consumer crashes?**
   The group coordinator notices (missed heartbeats or `max.poll.interval.ms`), rebalances, and the new owner resumes from the last committed offset. Uncommitted work is redone.

4. **How do you avoid losing acknowledged messages?**
   Replication factor 3, `acks=all`, `min.insync.replicas=2`, unclean leader election off, and on the consumer side commit only after processing.

5. **Retention vs compaction?**
   Retention deletes by age/size: an event stream. Compaction keeps the latest value per key: a changelog / table you can rebuild state from.

6. **What is consumer lag and why monitor it?**
   How far a group is behind the end of the log. Growing lag means consumers can't keep up (scale out up to the partition count, or speed up processing); it's also the freshness of every downstream view.

7. **How does Kafka achieve exactly-once?**
   Idempotent producer (producer id + sequence numbers) prevents duplicates from retries; transactions atomically write output records and consumer offsets (read-process-write); consumers use `read_committed`. It's exactly-once *within Kafka*; external side effects still need idempotency.

8. **How do you handle a poison message?**
   Don't retry forever on the main topic: bounded retries with back-off, then a dead-letter topic (Spring `DeadLetterPublishingRecoverer`), or non-blocking retry topics (`@RetryableTopic`).

9. **Why is increasing partitions risky?**
   Key-to-partition mapping changes, so new records for a key go to a different partition than old ones: per-key ordering breaks across the change and stateful consumers see keys move.

10. **When would you not use Kafka?**
    Small task queues needing per-message delay, priority or routing; request/response; very low volume where operating a cluster isn't worth it. RabbitMQ or SQS fits better.

---

## 16. References

- Jay Kreps, *The Log: What every software engineer should know about real-time data's unifying abstraction* (2013)
- Gwen Shapira et al., *Kafka: The Definitive Guide*, 2nd ed. (O'Reilly)
- Apache Kafka documentation: Design, Producer/Consumer configs, KIP-500 (KRaft), KIP-848 (new consumer rebalance protocol)
- Confluent blog, *Exactly-Once Semantics Are Possible: Here's How Kafka Does It*
- Spring for Apache Kafka reference documentation
