# Lab 10: Transactions

**Goal:** control transaction boundaries in Spring, prove atomic rollback, use optimistic locking, and batch large writes.
**Time:** 60 minutes. **Prerequisite:** Lab 05. **Reference:** [docs/09](../../docs/09-transactions-and-consistency.md).

## 1. Transactions in Neo4j

- Every Cypher statement runs in a transaction. Neo4j is fully **ACID** on a single instance.
- The isolation level is **read committed**. Writes take **write locks** on the nodes and relationships they change, held until commit. Two transactions that lock the same nodes in opposite order deadlock; Neo4j detects this and aborts one with `DeadlockDetected` (transient, so safe to retry).
- Three transaction types: **auto-commit** (a single statement; required for `CALL {} IN TRANSACTIONS`), **explicit** (`session.beginTransaction()`), and **transaction functions** (`session.executeWrite(tx -> ...)`, which the driver retries automatically on transient errors).

## 2. Spring `@Transactional`

Spring Boot registers a `Neo4jTransactionManager`. `@Transactional` methods get one Neo4j transaction, shared by repositories **and** `Neo4jClient`.

```java
@Transactional
public OrderResponse place(OrderRequest request) {
    var customer = customerService.load(request.customerId());
    List<OrderLine> lines = request.items().stream()
            .map(item -> new OrderLine(products.findById(item.productId())
                    .orElseThrow(() -> new NotFoundException("Product", item.productId())), item.quantity()))
            .toList();
    return OrderResponse.from(orders.save(new Order(customer, lines, Instant.now())));
}
```

`@Transactional(readOnly = true)` matters in a cluster: the routing driver sends read-only transactions to secondaries/followers.

### Prove the rollback

```powershell
$order = @{ customerId = "c6"; items = @(@{ productId = "p1"; quantity = 1 }, @{ productId = "nope"; quantity = 1 }) } | ConvertTo-Json -Depth 3
try { Invoke-RestMethod -Method Post http://localhost:8080/api/orders -Body $order -ContentType "application/json" } catch { $_.Exception.Response.StatusCode }
# NotFound
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD "MATCH (:Customer {id:'c6'})-[:PLACED]->(o) RETURN count(o);"
# 0, so nothing was half-written
```

This exact scenario is the test `CustomerApiIT.orderWithUnknownProductRollsBackCompletely`.

## 3. Optimistic locking with `@Version`

`Customer` has `@Version Long version`. SDN adds `WHERE n.version = $version` to the update and increments the version. If another request updated the node first, 0 rows match and you get `OptimisticLockingFailureException`, which `GlobalExceptionHandler` maps to **409**.

When to use which:

| Strategy | Use when |
|---|---|
| Optimistic (`@Version`) | Conflicts are rare and the user edits a form that was read earlier |
| Pessimistic (write lock early: `SET n._lock = true` or `MATCH ... SET` first in the tx) | Hot counters, inventory, conflicts are frequent |
| Idempotent writes (`MERGE`) | Retries and at-least-once messaging; `linkFriends` is idempotent |

## 4. See a lock wait (two Browser tabs)

Neo4j Browser runs each query in its own transaction, so use `cypher-shell` for an interactive explicit transaction:

```powershell
# Terminal 1
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD
neo4j@neo4j> :begin
neo4j@neo4j# MATCH (c:Customer {id:'c1'}) SET c.name = 'Alice (tx1)';
# do NOT commit yet

# Terminal 2
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD "MATCH (c:Customer {id:'c1'}) SET c.name = 'Alice (tx2)';"
# ...blocks, waiting for tx1's write lock

# Terminal 1
neo4j@neo4j# :commit        # terminal 2 now continues; the last writer wins
```

While it blocks, `SHOW TRANSACTIONS` in a third terminal shows the waiting transaction. Set the name back to Alice afterwards.

## 5. Batching big writes

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-10-transactions/transactions.cypher
```

`CALL { ... } IN TRANSACTIONS OF 250 ROWS` commits every 250 rows, so memory stays bounded and a failure loses one batch only. In Neo4j Browser, prefix such queries with `:auto`. From Java, run them with `session.run(...)` (auto-commit), **not** inside `@Transactional`.

## Checkpoint

- [ ] You saw the order rollback and the 409 on a stale update
- [ ] You know why `CALL IN TRANSACTIONS` cannot run inside `@Transactional`
