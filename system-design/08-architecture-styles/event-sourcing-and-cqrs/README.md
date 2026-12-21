# Event Sourcing and CQRS

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Two separate patterns that are often used together.

**CQRS (Command Query Responsibility Segregation)** uses **different models for writing and for reading**. Commands go through a model built to enforce rules; queries go to models built for the screens that read them.

**Event Sourcing** stores **the sequence of events** that happened to an entity instead of its current state. Current state is derived by replaying the events. The event log is the source of truth.

```mermaid
flowchart LR
    subgraph Write["Write side (commands)"]
        CMD["Command<br/>PlaceOrder"] --> AGG["Aggregate<br/>validates rules"]
        AGG --> ES[("Event store<br/>append-only")]
    end
    ES -->|"events"| PROJ["Projectors"]
    subgraph Read["Read side (queries)"]
        PROJ --> RM1[("Order summary<br/>PostgreSQL")]
        PROJ --> RM2[("Search index<br/>Elasticsearch")]
        PROJ --> RM3[("Dashboard counters<br/>Redis")]
        Q["Query"] --> RM1
    end
```

### State-oriented vs event-sourced storage

| Account table (state) | Account event stream (event sourced) |
|---|---|
| `id=42, balance=70` | `AccountOpened(42)` |
| | `MoneyDeposited(42, 100)` |
| | `MoneyWithdrawn(42, 50)` |
| | `MoneyDeposited(42, 20)` → replay gives balance 70 |

The table answers "what is the balance?". The stream also answers "how did it get there?", "what was it last Tuesday?" and questions nobody thought of when the system was built.

### They are independent

| | Without Event Sourcing | With Event Sourcing |
|---|---|---|
| **Without CQRS** | Classic CRUD | Rare: queries would replay streams every time |
| **With CQRS** | Separate read tables updated from the write model (often via outbox/CDC) | Event store for writes, projections for reads |

CQRS without Event Sourcing is common and much simpler. Event Sourcing practically requires CQRS, because the event store cannot answer queries like "all open orders over €100".

## 2. Why It Matters for an Architect

- **CQRS lets reads and writes scale and evolve separately.** Most systems read far more than they write; read models can be denormalised, cached and replicated without touching business rules.
- **Event Sourcing gives a complete audit log by construction** — valuable in finance, healthcare, logistics and anywhere "why is this value what it is?" matters.
- **New read models can be built from history.** Replay all events into a new projection to answer a question asked years later.
- **Events integrate naturally** with [event-driven architecture](../../06-messaging-and-streaming/event-driven-architecture): the events you store are the events you publish.
- **Both add real complexity.** Eventual consistency between write and read sides, event versioning, replays, snapshots, GDPR erasure in an immutable log. Use them for a bounded context that needs them, never as a system-wide default.

## 3. Scenario: Handling a Command

```mermaid
sequenceDiagram
    participant API as Controller
    participant H as Command handler
    participant ES as Event store
    participant A as Account aggregate
    participant P as Projector
    participant RM as Read model
    API->>H: Withdraw(accountId=42, 30)
    H->>ES: load stream "account-42"
    ES-->>H: events v1..v3
    H->>A: replay(events) → balance 70
    H->>A: withdraw(30)
    A-->>H: MoneyWithdrawn(42, 30)
    H->>ES: append(stream, expectedVersion=3, event)
    alt version still 3
        ES-->>H: ok, now v4
    else someone appended first
        ES-->>H: WrongExpectedVersion → reload and retry
    end
    ES-)P: MoneyWithdrawn (async)
    P->>RM: UPDATE balance = 40
```

Key points:

- **Optimistic concurrency per stream:** append succeeds only if the stream is still at the version you read. This replaces row locks.
- The aggregate **decides** (validates and emits events) and **applies** (updates in-memory state from events). Apply methods never fail; they only change state.
- Projections are updated **after** the append, so reads are eventually consistent.

## 4. Scenario: Projections and Read-your-writes

```mermaid
flowchart LR
    ES[("Event store")] -->|"subscribe from checkpoint"| PJ["Projector<br/>(idempotent)"]
    PJ --> RM[("Read model")]
    PJ --> CP[("Checkpoint:<br/>last processed position")]
```

| Concern | Approach |
|---|---|
| Projector restart | Store a checkpoint (position) with the read model in the same transaction |
| Duplicate events | Make handlers idempotent: upsert by id, or ignore events with position ≤ checkpoint |
| New projection | Replay from position 0 into a new table, then switch reads over (blue/green projection) |
| Bug in projection | Fix code, drop the read model, replay |
| User just wrote and reads stale data | Return the new version from the command; client waits until read model ≥ version, or reads that one entity from the write side |
| Lag monitoring | Metric: head position − projector checkpoint |

[Consistency models](../../01-fundamentals/consistency-models) matter here: CQRS read models are eventually consistent, and the UI must be designed for that.

## 5. Scenario: Snapshots and Long Streams

Replaying 10 events is instant; replaying 1,000,000 is not.

| Technique | How | When |
|---|---|---|
| **Snapshot** | Every N events, store serialized aggregate state + version; load snapshot then events after it | Long-lived aggregates (accounts, inventory items) |
| **Shorter streams** | Model aggregates around a lifecycle ("account-42-2026") and close them | Natural periods exist (fiscal year, shift) |
| **Closing the books** | Final event summarises state; new stream starts from it | Accounting-style domains |

Snapshots are a performance cache, not the source of truth: you can delete them and rebuild.

## 6. Scenario: Evolving Events

Events are stored forever, so their schema must evolve without rewriting history.

| Technique | Example |
|---|---|
| **Additive change** | Add optional field `currency`, default `EUR` when missing |
| **Upcasting** | On read, transform `MoneyWithdrawn v1` → `v2` before the aggregate sees it |
| **New event type** | `MoneyWithdrawnWithFee` instead of changing meaning of the old one |
| **Weak schema** | JSON with tolerant readers; ignore unknown fields |
| **Copy-transform** (last resort) | Migrate the whole store into a new one |

Never change what an existing event *means*. Events are facts in past tense: `OrderShipped`, not `ShipOrder`.

**Personal data:** an immutable log conflicts with the right to erasure. Use **crypto-shredding** (encrypt personal fields with a per-person key and delete the key) or keep personal data outside events and reference it by id.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Event Sourcing vs state storage | Full history, audit, temporal queries, replays | Simple, familiar, easy ad-hoc queries |
| CQRS vs single model | Optimised reads and writes, independent scaling | One model, immediate consistency, less code |
| Projections sync (same tx) vs async | Read-your-writes, but slower writes and coupling | Fast writes, scalable; eventual consistency |
| Dedicated event store vs RDBMS table | Subscriptions, stream versioning built in (EventStoreDB, Axon Server) | Fewer components; build append/version/subscribe yourself |
| Events as integration contract | One source of events | Internal events leak to other services; prefer separate public events |

## 8. Anti-patterns

- **Event sourcing the whole system,** including CRUD reference data.
- **CRUD events:** `OrderUpdated { allFields }` instead of business facts. No meaning, no audit value.
- **Querying the event store** for lists and searches instead of building projections.
- **Publishing internal events directly** as the public contract of a service, freezing the internal model.
- **Side effects in apply methods** (sending emails during replay sends them again).
- **No idempotency in projectors** and no checkpoint, so restarts double-count.
- **Ignoring versioning** until the first breaking change in production.
- **Using Kafka as the event store** for aggregates: no per-key optimistic concurrency and no efficient load-one-stream. Kafka is good for distributing events, not for sourcing aggregates.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Full ES/CQRS framework | Axon Framework + Axon Server |
| Event store | EventStoreDB (Java client), Marten-style tables in PostgreSQL, Eventuate |
| CQRS without ES | Spring Data repositories + projections fed by outbox / Debezium CDC |
| Distributing events | Kafka, Spring Cloud Stream |
| Read models | PostgreSQL, Elasticsearch, Redis, MongoDB |
| Upcasting | Axon upcasters, Jackson custom deserializers |

```java
// Hand-rolled aggregate: decide() returns events, apply() mutates state.
public final class Account {
    private UUID id;
    private BigDecimal balance = BigDecimal.ZERO;
    private long version;

    public static Account replay(List<AccountEvent> history) {
        Account a = new Account();
        history.forEach(a::apply);
        return a;
    }

    public List<AccountEvent> withdraw(BigDecimal amount) {          // decide
        if (balance.compareTo(amount) < 0) throw new InsufficientFunds(id, balance, amount);
        return List.of(new MoneyWithdrawn(id, amount, Instant.now()));
    }

    void apply(AccountEvent e) {                                    // evolve: never fails, no side effects
        switch (e) {
            case AccountOpened o   -> this.id = o.accountId();
            case MoneyDeposited d  -> this.balance = balance.add(d.amount());
            case MoneyWithdrawn w  -> this.balance = balance.subtract(w.amount());
        }
        version++;
    }
}

public sealed interface AccountEvent permits AccountOpened, MoneyDeposited, MoneyWithdrawn {}
```

```sql
-- Minimal event store in PostgreSQL: the unique key gives optimistic concurrency.
CREATE TABLE events (
    global_position BIGSERIAL PRIMARY KEY,
    stream_id       TEXT        NOT NULL,
    version         BIGINT      NOT NULL,
    type            TEXT        NOT NULL,
    data            JSONB       NOT NULL,
    metadata        JSONB       NOT NULL,     -- correlation id, causation id, user, schema version
    occurred_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (stream_id, version)               -- second writer at the same version fails
);
```

A gap-free read of `global_position` needs care: concurrent transactions can commit out of order, so projectors should read only positions older than the oldest in-flight transaction, or use a dedicated event store.

## 10. Design Checklist

- [ ] ES/CQRS limited to bounded contexts that need history, audit or very different read shapes
- [ ] Events named as past-tense business facts with a schema version
- [ ] Optimistic concurrency on append (expected version)
- [ ] Projectors idempotent with stored checkpoints; lag is monitored
- [ ] UI and APIs designed for eventual consistency (version echo, pending states)
- [ ] Snapshot strategy for long streams
- [ ] Upcasting/versioning strategy decided before first release
- [ ] Personal data handled with crypto-shredding or kept out of events
- [ ] Internal events separated from published integration events

---

## 11. Interview Questions

1. **What is CQRS?**
   Separate models for commands (writes) and queries (reads), so each can be optimised and scaled independently.

2. **What is Event Sourcing?**
   Persisting the sequence of state-changing events instead of current state; state is rebuilt by replaying them.

3. **Can you use CQRS without Event Sourcing?**
   Yes, and it is the more common case: write to normal tables and update read models via events, outbox or CDC.

4. **How do you handle concurrent writes in an event-sourced system?**
   Optimistic concurrency: append with the expected stream version and retry on conflict.

5. **How do you make loading fast for aggregates with many events?**
   Snapshots, or model shorter-lived streams.

6. **How do you change an event's schema?**
   Additive changes, upcasters on read, or new event types; never rewrite the meaning of stored events.

7. **How do you handle GDPR erasure with an immutable log?**
   Crypto-shredding, or store personal data outside the event stream and reference it.

8. **What are the downsides?**
   Eventual consistency, more moving parts, versioning, harder ad-hoc queries, and a steep learning curve.

---

## 12. References

- Greg Young, *CQRS Documents* (2010) and *Versioning in an Event Sourced System* (Leanpub)
- Martin Fowler, *Event Sourcing* (2005) and *CQRS* (2011)
- Microsoft, *Exploring CQRS and Event Sourcing* (patterns & practices)
- Oskar Dudycz, *event-driven.io* articles on projections and snapshots
- Axon Framework reference guide
- Mathias Verraes, *Crypto-shredding*
