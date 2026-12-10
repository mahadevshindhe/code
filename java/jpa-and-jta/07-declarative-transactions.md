# 7. Declarative Transaction Management

[← JTA Architecture](06-jta-architecture.md) · [Index](README.md) · [Next: Distributed Transactions →](08-distributed-transactions.md)

There are three declarative models you will meet:

| Model | Annotation | Interceptor | Default rollback |
|-------|-----------|-------------|------------------|
| EJB CMT | `@TransactionAttribute(TransactionAttributeType.X)` | EJB container | System (unchecked) exceptions + `RemoteException`. Application exceptions only with `@ApplicationException(rollback = true)`. |
| Jakarta (CDI) | `@jakarta.transaction.Transactional(TxType.X)` | CDI interceptor | `RuntimeException`. Checked exceptions **do not** roll back. Configure with `rollbackOn` / `dontRollbackOn`. |
| Spring | `@org.springframework.transaction.annotation.Transactional` | AOP proxy + `PlatformTransactionManager` | `RuntimeException` and `Error`. Checked exceptions **do not** roll back. Configure with `rollbackFor` / `noRollbackFor`. |

Spring honors `@jakarta.transaction.Transactional` too, but with fewer attributes (no isolation, timeout or readOnly). Prefer Spring's annotation in Spring apps.

## 7.1 Propagation

| Propagation | Caller has a transaction | Caller has none | Typical use |
|-------------|--------------------------|-----------------|-------------|
| `REQUIRED` (default) | Join it | Start a new one | Almost everything |
| `REQUIRES_NEW` | **Suspend** it, start an independent one | Start a new one | Audit logs or outbox entries that must persist even if the caller rolls back. Sequence and number allocation. |
| `MANDATORY` | Join it | Throw an exception | Repository or domain-service methods that must run inside a caller's transaction |
| `SUPPORTS` | Join it | Run without one | Reads that work either way (use sparingly) |
| `NOT_SUPPORTED` | Suspend it, run without | Run without | Long non-transactional work called from inside a transaction |
| `NEVER` | Throw an exception | Run without | Guard: must not be called inside a transaction |
| `NESTED` (Spring only) | **Savepoint** in the same physical transaction | Start a new one | Partial rollback (needs JDBC savepoints; `DataSourceTransactionManager`, and `JpaTransactionManager` only for JDBC operations, not JPA flushes) |

### REQUIRES_NEW pitfalls
- It needs a **second connection** while the first is suspended. Under load with pool size N, N concurrent outer transactions can **deadlock the pool**. Size the pool for it, or avoid the pattern on hot paths.
- The inner transaction commits independently. If the outer one then rolls back, the inner effects **stay**. Make sure that is what you want.
- Entities loaded in the outer persistence context are **not** visible as managed in the inner one (separate EM).

## 7.2 Rollback rules

```java
@Transactional(rollbackFor = Exception.class)                // Spring: also roll back on checked exceptions
@Transactional(rollbackOn = PaymentDeclinedException.class)  // Jakarta
@Transactional(noRollbackFor = NotificationFailedException.class)
```

- **Checked exceptions commit by default** in both Spring and Jakarta. This surprises people. Many teams set `rollbackFor = Exception.class` as a convention, or use only unchecked domain exceptions.
- Once a participating method throws a rollback-triggering exception, the **shared** transaction is marked rollback-only. If the outer method catches it and continues, the commit fails with Spring's `UnexpectedRollbackException`. Catching an exception does not undo the mark.
- Mark explicitly: `TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()` (Spring), or `TransactionSynchronizationRegistry.setRollbackOnly()` (Jakarta).

## 7.3 Isolation, timeout, read-only (Spring)

```java
@Transactional(isolation = Isolation.REPEATABLE_READ, timeout = 5, readOnly = true)
```

- Isolation applies only when the method **starts** the transaction. A joined transaction keeps its existing level (Spring can validate this with `validateExistingTransaction`).
- `JpaTransactionManager` supports custom isolation only through `HibernateJpaDialect`. `JtaTransactionManager` needs `allowCustomIsolationLevels` and TM support.
- `timeout` is in seconds and applies to the whole transaction (Spring propagates it to JDBC statement timeouts with JPA).
- `readOnly = true` is a **hint**: Hibernate flush mode MANUAL, no snapshots, `Connection.setReadOnly(true)`, and possibly replica routing.

## 7.4 The proxy trap (most common bug)

Spring (and CDI) apply transactions through a **proxy around the bean**. Only calls that **go through the proxy** are intercepted.

```java
@Service
public class OrderService {

    public void placeAll(List<Order> orders) {
        for (Order o : orders) {
            this.place(o);          // ❌ self-invocation: skips the proxy, so NO new transaction
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void place(Order o) { ... }
}
```

Things that silently disable `@Transactional`:

| Cause | Why | Fix |
|-------|-----|-----|
| Self-invocation (`this.method()`) | Bypasses the proxy | Move the method to another bean, inject self lazily, or use `TransactionTemplate` |
| `private` method | Proxies cannot intercept it | Make it public, on a bean boundary (Spring 6 supports protected/package-private for class-based proxies) |
| `final` class or method (CGLIB) | Cannot be overridden | Remove `final` (Kotlin: `allopen` / `kotlin-spring` plugin) |
| Object created with `new` | Not a Spring bean | Inject it |
| Calling it from `@PostConstruct` | The proxy may not be ready yet | Use `ApplicationReadyEvent` or `TransactionTemplate` |
| Wrong annotation import + missing config | No interceptor | Check `@EnableTransactionManagement` (auto in Boot) |
| Work on another thread (`@Async`, `CompletableFuture`, parallel streams, virtual threads you start yourself) | Transactions are **thread-bound** | Start the transaction inside the async task. Pass ids, not entities. |

### Programmatic alternative

```java
private final TransactionTemplate tx;     // Spring

public void placeAll(List<Order> orders) {
    for (Order o : orders) {
        tx.executeWithoutResult(status -> place(o));   // one transaction per order, explicit
    }
}
```

`TransactionTemplate` (or JPA 3.2 `emf.runInTransaction`) is clearer when the boundary is the *point* of the code, such as loops, batch chunks or retries.

## 7.5 Choosing the Spring transaction manager

| Manager | Resources | Notes |
|---------|-----------|-------|
| `JpaTransactionManager` | One JPA EMF (and JDBC on the same DataSource) | **Default in Spring Boot.** Use it unless you need XA. |
| `DataSourceTransactionManager` / `JdbcTransactionManager` | One DataSource (JDBC, MyBatis, jOOQ) | |
| `JtaTransactionManager` | Any number of XA resources via a JTA TM | App server, or Narayana/Atomikos embedded |
| `KafkaTransactionManager` | Kafka producer | Kafka-only transactions |
| `R2dbcTransactionManager` / `ReactiveTransactionManager` | Reactive | The transaction lives in the Reactor context, not a thread-local |

Multiple managers: qualify them with `@Transactional(transactionManager = "ordersTx")`. **Do not** rely on `ChainedTransactionManager` (deprecated) to fake atomicity. It does best-effort sequential commits.

## 7.6 Transaction events and hooks

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void onOrderPlaced(OrderPlaced e) {
    mailer.sendConfirmation(e.orderId());    // runs only if the commit succeeded
}
```

- Spring `@TransactionalEventListener` phases: `BEFORE_COMMIT`, `AFTER_COMMIT` (default), `AFTER_ROLLBACK`, `AFTER_COMPLETION`.
- JTA: `Synchronization.afterCompletion(status)`. CDI: `@Observes(during = TransactionPhase.AFTER_SUCCESS)`.
- **Caveat:** `AFTER_COMMIT` runs after the data is durable but **is not itself guaranteed**. A crash here loses the side effect, so this is "best effort after commit". For guaranteed delivery use the **outbox** ([08](08-distributed-transactions.md)). Also, database writes inside an `AFTER_COMMIT` listener need `REQUIRES_NEW`.

## 7.7 Where to put the boundary

```
Controller      (no @Transactional: HTTP, validation, mapping)
   │
Application service  ◄── @Transactional HERE (one use case = one transaction)
   │
Domain model    (entities/aggregates, no transaction or infrastructure awareness)
   │
Repository      (@Transactional(propagation = MANDATORY) is a useful guard)
```

- One use case, one transaction, ideally one aggregate.
- Read-only queries: `@Transactional(readOnly = true)` at class level, with write methods overriding it.
- Never span a transaction across a user's think time or a remote call.

## 7.8 Testing transactions

- Spring `@Transactional` on tests rolls back after each test. That is convenient, but it **hides flush problems and lazy-init errors**, because everything happens in one persistence context that is never committed. For important paths, write tests **without** a test-managed transaction and clean up explicitly, or call `em.flush(); em.clear();` before asserting.
- `@DataJpaTest` = JPA slice + transactional rollback. Pair it with Testcontainers (`@AutoConfigureTestDatabase(replace = NONE)`).
- Test the rollback rules: throw checked and unchecked exceptions and assert the database state.
- Test concurrency: two threads, each in its own transaction, then assert an `OptimisticLockException` or the correct final state.
