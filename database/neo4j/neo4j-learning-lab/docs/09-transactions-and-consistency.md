# 09: Transactions and Consistency

## 1. What is it?

Neo4j is a fully **ACID** transactional database. Every read and write happens inside a transaction, which commits atomically or rolls back entirely.

## 2. Why do we need it?

Graph writes usually touch several nodes and relationships: an order with its lines, a moved friendship. Without atomicity you get half-built subgraphs. Without isolation you get lost updates.

## 3. How does it work internally?

| Property | How Neo4j provides it |
|---|---|
| **Atomicity** | Changes are kept as transaction state and applied at commit; on failure they are discarded |
| **Consistency** | Constraints are checked at commit; relationships can never dangle |
| **Isolation** | **Read committed**. Writes take exclusive locks on the modified nodes and relationships (both end nodes for relationship changes), held until commit |
| **Durability** | The commit is written and fsynced to the transaction log (WAL) before it is acknowledged |

**Deadlocks** are detected automatically. One transaction is aborted with `Neo.TransientError.Transaction.DeadlockDetected`. Transient errors are safe to retry, and the driver's transaction functions do so automatically.

**Read committed** means a repeated read in the same transaction can see newly committed data, and two transactions can read the same value and both write a derived value (a lost update) unless you lock or version.

**In a cluster** (Enterprise), commits go through Raft. A write is committed once a majority of primaries have it. Reads from secondaries can lag, and **bookmarks** give *causal consistency* (read-your-own-writes across sessions). The Spring integration passes bookmarks automatically within the application (`BookmarkManager`).

## 4. Important concepts

| Transaction type | API | Notes |
|---|---|---|
| Auto-commit (implicit) | `session.run(cypher)` | Required for `CALL {} IN TRANSACTIONS` and `LOAD CSV` periodic batching. No automatic retry |
| Explicit | `session.beginTransaction()` | Full control; you handle the retries |
| Transaction function | `session.executeWrite(tx -> ...)` / `executeRead` | **Recommended** with the plain driver: automatic retry on transient errors |
| Spring-managed | `@Transactional` | `Neo4jTransactionManager` binds one transaction to the thread for repositories and `Neo4jClient` |

### Concurrency strategies

| Strategy | Mechanism | Use when |
|---|---|---|
| Optimistic | `@Version` in SDN (`WHERE n.version = $v`) | Rare conflicts, user edits |
| Pessimistic | Take a write lock early in the tx (`MATCH (n) SET n._lock = true` as the first statement) | Hot spots: counters, stock |
| Idempotent | `MERGE` + uniqueness constraints | Retries, at-least-once messaging |
| Commutative | `SET n.count = n.count + 1` in one statement (atomic under the write lock) | Counters |

## 5. Architecture explanation

```mermaid
sequenceDiagram
    participant S as OrderService.place (@Transactional)
    participant TM as Neo4jTransactionManager
    participant DB as Neo4j
    S->>TM: begin
    TM->>DB: BEGIN (Bolt)
    S->>DB: MATCH customer (read)
    S->>DB: MATCH product p1 (read)
    S->>DB: MATCH product 'nope' → empty → NotFoundException
    S-->>TM: exception propagates
    TM->>DB: ROLLBACK
    Note over DB: nothing written - no Order, no PLACED, no CONTAINS
```

This is verified by `CustomerApiIT.orderWithUnknownProductRollsBackCompletely` and in [Lab 10](../labs/lab-10-transactions/README.md).

## 6. Real-world use cases

- Order placement: one transaction for the whole order subgraph.
- Money movement in fraud graphs: transfer edges plus balance updates atomically.
- IAM changes: grant and revoke with a version check, so two admins do not overwrite each other.

## 7. Comparison with RDBMS

| | PostgreSQL | Neo4j |
|---|---|---|
| Default isolation | Read committed (configurable up to serializable) | Read committed (fixed) |
| Locks | Row locks, MVCC readers never block | Entity write locks; readers do not take locks by default |
| Deadlock handling | Detect and abort | Detect and abort (a transient error) |
| Distributed commit | Synchronous replication options | Raft majority (Enterprise cluster) |

## 8. Java and Spring Boot implementation

```java
@Service
public class OrderService {
    @Transactional                                   // one Neo4j transaction
    public OrderResponse place(OrderRequest request) { ... }

    @Transactional(readOnly = true)                  // routed to readers in a cluster
    public OrderResponse get(String id) { ... }
}
```

Plain-driver equivalent with automatic retries:

```java
try (var session = driver.session(SessionConfig.forDatabase("neo4j"))) {
    session.executeWrite(tx -> tx.run("MATCH (c:Customer {id:$id}) SET c.name = $name",
            Map.of("id", "c1", "name", "Alice")).consume());
}
```

Spring retries: `@Transactional` methods are **not** retried automatically. For transient errors (deadlocks), add Spring Retry or Resilience4j around the service method, or design the operations to be idempotent.

Batch writes must **not** run inside `@Transactional`, because they need auto-commit:

```java
// outside any @Transactional
try (var session = driver.session()) {
    session.run("UNWIND $rows AS r CALL (r) { MERGE (p:Product {id: r.id}) SET p += r } IN TRANSACTIONS OF 1000 ROWS",
            Map.of("rows", rows)).consume();
}
```

## 9. Best practices

- Keep transactions short, with no remote calls inside them.
- One use case equals one transaction (the service method).
- `readOnly = true` for queries.
- Batch large writes (1k-10k rows per transaction).
- Make writes idempotent (`MERGE`), so retries are safe.
- Lock nodes in a consistent order to reduce deadlocks.

## 10. Common mistakes

- Millions of updates in one transaction: heap exhaustion.
- Expecting serializable isolation: lost updates without `@Version` or explicit locking.
- Calling `CALL {} IN TRANSACTIONS` inside `@Transactional`: `A query with 'CALL { ... } IN TRANSACTIONS' can only be executed in an implicit transaction`.
- Self-invocation of `@Transactional` methods inside the same bean (no proxy, no transaction).

## 11. When should a Solution Architect care?

When defining consistency requirements per use case: is eventual consistency acceptable for the graph read model (ADR-006)? Does any flow need cross-store atomicity? (Avoid it: use outbox/CDC.) What is the retry policy for transient errors?

## 12. Interview questions

1. Which isolation level does Neo4j provide, and what anomaly must you guard against?
2. How does `@Version` work in SDN?
3. Why must `CALL {} IN TRANSACTIONS` run in an auto-commit transaction?
4. What are bookmarks, and when do you need them?
5. How do you make Neo4j writes safe under at-least-once message delivery?
