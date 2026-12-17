# Event-Driven Architecture

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

In an event-driven architecture (EDA) services communicate by publishing **events**, facts about something that already happened (`OrderPlaced`, `PaymentCaptured`), instead of calling each other. The publisher doesn't know who listens; listeners decide for themselves what to do.

### Commands, events and queries

| Message | Meaning | Naming | Receivers | Coupling |
|---|---|---|---|---|
| **Command** | "Please do X" (may be refused) | Imperative: `ReserveStock` | Exactly one handler | Sender knows the receiver |
| **Event** | "X happened" (can't be refused) | Past tense: `StockReserved` | Zero or more subscribers | Sender knows nobody |
| **Query** | "Tell me X" | `GetOrder` | One | Synchronous |

### Four different things people call "event-driven" (Martin Fowler)

| Pattern | What the event carries | Gains | Costs |
|---|---|---|---|
| **Event notification** | Just an id: "order 42 changed" | Loose coupling, tiny events | Consumers call back for details (load + runtime coupling) |
| **Event-carried state transfer** | The changed data: address, price… | Consumers keep a local copy and work while the source is down | Data duplication, eventual consistency, bigger events |
| **Event sourcing** | Every state change, stored forever as the source of truth | Full audit, temporal queries, rebuild any view | Harder to query, schema evolution of old events, learning curve |
| **CQRS** | (Often combined) separate write model and read models fed by events | Read models optimized per query | Eventual consistency between write and read side |

### Choreography vs orchestration

- **Choreography:** each service reacts to events and emits its own (the demo: `OrderPlaced → StockReserved → OrderConfirmed`). No coordinator, very loose coupling, but the end-to-end flow exists only implicitly across services.
- **Orchestration:** a coordinator (saga orchestrator, workflow engine such as Temporal or Camunda) sends commands and tracks the state. The flow is explicit and visible, but the orchestrator knows every participant. See [Saga Pattern](../../07-distributed-systems/saga-pattern).

## 2. Why It Matters for an Architect

- **Coupling moves from runtime to schema.** Services no longer need each other up, but every event schema becomes a public contract with many unknown consumers: version it, register it, never break it.
- **Eventual consistency is the default.** The UI and the business must accept "order received, confirmation follows". Design for it explicitly (status fields, pending states, notifications).
- **Extensibility:** a new capability (fraud scoring, loyalty points) subscribes to existing events without changing the producers.
- **Observability gets harder:** no call stack spans the flow. You need correlation ids, distributed tracing through the broker, and a way to answer "where is order 42 stuck?".
- **Every consumer must handle** duplicates, out-of-order events and events it doesn't understand yet.
- **Atomicity:** "update my DB and publish the event" must not be a dual write. Use the [Transactional Outbox](../transactional-outbox).

## 3. Scenario: Choreography

[`EdaDemo.choreography`](src/main/java/com/sysdesign/eda/EdaDemo.java) on the in-process [`EventBus`](src/main/java/com/sysdesign/eda/EventBus.java):

```
OrderPlaced(o-1, book)  → inventory: StockReserved(o-1)   → orders: OrderConfirmed(o-1) → email (fails, isolated)
OrderPlaced(o-2, lamp)  → inventory: StockRejected(o-2)   → orders: OrderCancelled(o-2)
```

Order and Inventory never call each other. The failing email handler is recorded and doesn't break the flow; across a broker it would be retried and eventually dead-lettered. Note what's missing: nothing shows the whole flow in one place, and adding a step means finding every service that reacts. When a flow has more than 4–5 steps or needs compensation logic, orchestration is usually clearer.

## 4. Scenario: Event-Carried State Transfer

Shipping subscribes to `CustomerAddressChanged` and keeps its own `customerId → address` table. When it ships, it reads locally: no synchronous call to Customer, so Customer can be down. The price is a copy that is briefly stale and must be kept in sync (include a version or timestamp in the event so out-of-order updates don't overwrite newer data).

## 5. Scenario: Event Sourcing

[`BankAccount`](src/main/java/com/sysdesign/eda/BankAccount.java) stores no balance. Its state is a fold over the stream `Opened, Deposited(10000), Withdrawn(2500)` → 7500. Commands (`withdraw`) check the rules against the current state and return new events, or throw: a rejected command writes nothing.

Benefits: complete audit trail (finance, healthcare, regulated domains), debugging by replay, temporal queries ("balance on March 1st"), new read models from old history. Costs: snapshots needed for long streams, every event version must be readable forever (upcasters), GDPR erasure needs crypto-shredding or tombstoning, and querying "all accounts over 1000" needs a projection.

## 6. Scenario: Optimistic Concurrency

[`EventStore.append`](src/main/java/com/sysdesign/eda/EventStore.java) takes the version the writer read. Two requests both read version 2 of `acc-2` (balance 5000) and both withdraw 4000. A appends first (now version 3); B's append with `expectedVersion=2` is rejected. B reloads, re-runs the command on fresh state, and gets "insufficient funds". Without the check, both withdrawals would be written and the balance would go to −3000.

In a relational event store this is a unique constraint on `(stream_id, version)`.

## 7. Scenario: Projections Are Disposable

A projection (read model) subscribes to the store and maintains totals. A *new* projection added later reads `readAll(0)` and builds itself from history. Because projections can be rebuilt, you can change a read model's schema by building a new one alongside and switching over: no data migration of the source of truth.

## 8. Event Design Guidelines

- **Past tense, business language:** `OrderShipped`, not `OrderStatusUpdated` or `UpdateOrderTable`.
- **Envelope:** `eventId` (dedup), `type`, `version`, `occurredAt`, `aggregateId` (partition key), `correlationId`/`causationId` (tracing), `source`. CloudEvents is a standard envelope.
- **Schema evolution:** add optional fields only; never rename or remove; never change meaning. Use a schema registry with BACKWARD (or FULL) compatibility. Breaking change = new event type (`OrderPlacedV2`) published side by side during migration.
- **Size:** carry what consumers need to act, not the whole aggregate graph; avoid personal data you don't need (it's hard to delete from logs).
- **Internal vs public events:** keep fine-grained domain events inside a bounded context; publish fewer, stable *integration events* to others.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Interaction | Request/response: simple, immediate, temporal coupling | Events: decoupled, extensible, eventually consistent, harder to trace |
| Flow control | Choreography: no coordinator, implicit flow | Orchestration: explicit flow and compensation, central knowledge |
| Event content | Notification (thin): small, consumers call back | State transfer (fat): autonomous consumers, duplicated data |
| Persistence | State-based (CRUD) + published events | Event sourcing: audit and replay, more complexity |
| Read side | Same model for reads and writes | CQRS: tailored read models, eventual consistency |

## 10. Anti-patterns

- **Dual writes** (DB commit then publish) without an outbox.
- **Commands disguised as events:** `SendWelcomeEmailRequested` published for exactly one consumer. That's a command; send it to a queue.
- **"Entity changed" events with the full row** and no business meaning: consumers have to diff to understand what happened.
- **Event chains nobody can see:** five hops of choreography with no tracing or flow documentation.
- **Breaking schema changes** deployed producer-first.
- **Event sourcing everywhere,** including simple CRUD contexts that gain nothing from it.
- **Synchronous calls back to the publisher** for every event (notification pattern at high volume).
- **Assuming in-order, exactly-once delivery** across a broker.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| In-process events | Spring `ApplicationEventPublisher`, `@EventListener`, `@TransactionalEventListener(phase = AFTER_COMMIT)` |
| Modular monolith events | Spring Modulith: `@ApplicationModuleListener`, Event Publication Registry (a built-in outbox), event externalization to Kafka/AMQP |
| Across services | Spring Cloud Stream, Spring for Apache Kafka, Spring AMQP |
| Event sourcing / CQRS | Axon Framework + Axon Server, EventStoreDB Java client, or a Postgres table with `(stream_id, version)` unique key |
| Orchestration | Temporal Java SDK, Camunda 8, Spring State Machine, Axon sagas |
| Contracts | AsyncAPI specs, Avro / Protobuf + Schema Registry, CloudEvents Java SDK, Spring Cloud Contract for messaging |
| Tracing | Micrometer Tracing / OpenTelemetry propagating context through Kafka and RabbitMQ headers |

```java
// Spring Modulith: published in the same transaction as the order, delivered after commit,
// recorded in the event_publication table until the listener completes (retried on restart).
@Transactional
public void place(Order order) {
    orders.save(order);
    events.publishEvent(new OrderPlaced(order.id(), order.lines()));
}

@ApplicationModuleListener          // async, own transaction, after commit
void on(OrderPlaced event) {
    inventory.reserve(event.orderId(), event.lines());
}
```

## 12. Design Checklist

- [ ] Commands, events and queries distinguished; events named in past tense business language
- [ ] Event envelope with id, type, version, timestamps, correlation/causation ids
- [ ] Schemas registered with a compatibility policy; evolution rules written down
- [ ] Publishing atomic with state changes (outbox or event-sourced store)
- [ ] Consumers idempotent and tolerant of reordering (versions / timestamps)
- [ ] Choreography vs orchestration decided per flow; flows documented
- [ ] Tracing across the broker; a way to find stuck business transactions
- [ ] UI and business rules designed for eventual consistency

## 13. Code Examples

| Class | Scenario |
|---|---|
| [`EventBus`](src/main/java/com/sysdesign/eda/EventBus.java) | Type-based in-process pub/sub with failure isolation |
| [`EventStore`](src/main/java/com/sysdesign/eda/EventStore.java) | Streams, expected-version concurrency control, global position, subscriptions |
| [`BankAccount`](src/main/java/com/sysdesign/eda/BankAccount.java) | Event-sourced aggregate with sealed event types and pattern matching |
| [`EdaDemo`](src/main/java/com/sysdesign/eda/EdaDemo.java) | Choreography, state transfer, event sourcing, concurrency, projections |

### Run it

From `06-messaging-and-streaming/`:

```bash
mvn test -pl event-driven-architecture
java -cp event-driven-architecture/target/classes com.sysdesign.eda.EdaDemo
```

---

## 14. Interview Questions

1. **Event vs command?**
   A command asks one receiver to do something and may be rejected; an event states a fact to anyone interested. Commands couple the sender to a receiver; events don't.

2. **Choreography or orchestration?**
   Choreography for short flows with independent reactions; orchestration when the flow is long, needs compensation and timeouts, or must be visible and auditable in one place.

3. **What is event-carried state transfer?**
   Events include the changed data so consumers keep a local copy and stop calling the source: better autonomy and availability, at the cost of duplicated, eventually consistent data.

4. **What is event sourcing and when would you use it?**
   Storing the sequence of state-changing events as the source of truth and deriving state by replay. Use it where audit, history and temporal queries matter (ledgers, orders, compliance); avoid it for simple CRUD.

5. **How do you handle concurrent writes in an event-sourced system?**
   Optimistic concurrency: append with the expected stream version; on conflict, reload and retry the command.

6. **How do you evolve event schemas?**
   Additive, backward-compatible changes with a schema registry; upcasters that turn old versions into the current shape when reading; new event types for breaking changes.

7. **How do you keep the database and published events consistent?**
   Transactional outbox (or CDC on the outbox table), or event sourcing where the event store *is* the database. Never a plain dual write.

8. **What is CQRS and does it require event sourcing?**
   Separate models for writes and reads, with read models updated from changes. It doesn't require event sourcing; a CDC feed or domain events from a normal database work too.

9. **How do you debug an event-driven flow?**
   Correlation ids in every event, distributed tracing through broker headers, structured logs, and a business-level view of process state (status per order, stuck-process alerts).

---

## 15. References

- Martin Fowler, *What do you mean by "Event-Driven"?* (2017)
- Greg Young, *CQRS Documents* and *Versioning in an Event Sourced System*
- Vaughn Vernon, *Implementing Domain-Driven Design* (Domain Events)
- Chris Richardson, *Microservices Patterns* (ch. 3–6: messaging, sagas, event sourcing)
- Ben Stopford, *Designing Event-Driven Systems* (O'Reilly / Confluent, free e-book)
- CloudEvents specification (CNCF); AsyncAPI specification
- Spring Modulith reference documentation (Events)
