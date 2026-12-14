# Lab 08 – Java and Spring Boot Integration (topics 90–107)

Docs: [08-java-spring-boot-integration.md](../../docs/08-java-spring-boot-integration.md)

A Spring Boot project whose **tests are the lab**. Every test runs against a real MySQL 8.4 started by Testcontainers. You don't need the compose server, only Docker.

```bash
mvn test                                     # all 39 tests, ~2-3 minutes (first run downloads dependencies)
mvn test -Dtest=NPlusOneTest                 # one topic
mvn test -Dtest=LoadTest -Dload.threads=64 -Dload.seconds=10
```

Stack: Java 21+, **Spring Boot 4.2** (Spring Framework 7, Hibernate 7.4, Flyway 12, Testcontainers 2), MySQL Connector/J.
The docs use Boot 3 examples, and the APIs used here are the same apart from:
- the separate `spring-boot-starter-flyway`;
- the Testcontainers 2 coordinates: `testcontainers-mysql`, class `org.testcontainers.mysql.MySQLContainer`.

## Layout

```
src/main/java/com/example/shop
  domain/    Customer, Product (@Version), PurchaseOrder -> table orders, OrderItem, OutboxEvent, Payment, AuditEntry
  repo/      Spring Data repositories: derived queries, @EntityGraph, projections, @Lock, @Modifying, SKIP LOCKED
  service/   OrderService (order + outbox in one tx), InventoryService (optimistic / pessimistic / atomic),
             AuditService + PropagationDemoService, OutboxRelay, CustomerStatsProjector (CQRS),
             PlaceOrderSaga, CatalogService (@Cacheable)
  query/     OrderQueries: JdbcClient, offset vs keyset pagination
src/main/resources
  application.yml           HikariCP, JPA (open-in-view off, ddl-auto validate), Connector/J properties
  db/migration/V1, V2       Flyway owns the schema
src/test/java/com/example/shop
  AbstractMySqlIT           one shared MySQL 8.4 container + @ServiceConnection + clean tables per test
```

## Topic → test map

| Topic | Test | What it proves |
|---|---|---|
| 90 JDBC architecture | `JdbcBasicsTest` | `PreparedStatement` round trip, SQLState `23000` / error 1062, `DuplicateKeyException`, SQL injection with concatenation |
| 91 Connector/J | `JdbcBasicsTest`, `BatchInsertTest` | `sslMode=REQUIRED` gives TLS 1.3; `rewriteBatchedStatements` turns 5,000 INSERTs into 5 |
| 92 Spring Data JPA | `FlywayAndMappingTest` | Record projection, `@Modifying` bulk update |
| 93 Hibernate | `FlywayAndMappingTest` | Dirty checking with no `save()`, `@Version` bump, `ddl-auto=validate` |
| 94, 95 Relationships, lazy/eager | `NPlusOneTest` | `LazyInitializationException` once outside the transaction |
| 55 N+1 | `NPlusOneTest` | 21 statements with a lazy loop vs 1 with `@EntityGraph` |
| 96 `@Transactional` | `TransactionPropagationTest` | Checked exceptions commit; `rollbackFor`; self-invocation ignores the annotation; swallowed inner failure gives `UnexpectedRollbackException` |
| 97 Propagation | `TransactionPropagationTest` | `REQUIRES_NEW` survives the outer rollback; `MANDATORY` |
| 38–44, 98 Isolation | `IsolationLevelTest` | RR snapshot vs RC; a `FOR SHARE` current read sees the latest commit |
| 47 Deadlocks | `DeadlockRetryTest` | Opposite lock order gives 1213, mapped to `PessimisticLockingFailureException`; retry fixes it |
| 45, 100 Optimistic locking | `LockingStrategiesTest` | Stale write rejected; retry loop with backoff |
| 101 Pessimistic locking | `LockingStrategiesTest` | `FOR UPDATE` never oversells; lock-wait timeout; the atomic conditional update needs no lock |
| 56, 99 HikariCP | `HikariPoolTest` | Exhaustion fails fast (`connection-timeout`); `maxLifetime` < `wait_timeout`; session variables leak between borrowers |
| 57 Pagination | `KeysetPaginationTest` | Keyset walks every row once (ties broken by id); offset pages shift on insert |
| 58 Batching | `BatchInsertTest` | Server-side statement count (`Com_insert`) and timing |
| 59 Caching | `CachingTest` | Cache hit runs 0 SQL statements; `@CacheEvict` on update |
| 62 Load testing | `LoadTest` | Throughput and p50/p95/p99 through the pool |
| 80, 103 Database per service | `DatabasePerServiceTest` | A service account cannot read another schema (1142) or run DDL |
| 102 Flyway | `FlywayAndMappingTest` | Migrations V1, V2 applied and validated by Hibernate |
| 104 Outbox | `OutboxTest` | Event commits atomically with the order; two relays split the work with `SKIP LOCKED` |
| 105 Saga | `SagaTest` | Declined payment triggers compensation: stock released, order CANCELLED, events emitted |
| 106 CQRS | `CqrsProjectionTest` | Read model built from events; redelivered events are ignored (inbox table) |
| 107 Testcontainers | `AbstractMySqlIT` | Singleton container, `@ServiceConnection`, Flyway on the container |

## Exercises

1. **N+1 (55).** Add `spring.jpa.properties.hibernate.default_batch_fetch_size: 50` to `application.yml` and rerun `NPlusOneTest`. How many statements does the lazy loop need now, and why? Update the assertion.
2. **Isolation (98).** Add a test proving that **REPEATABLE READ does not prevent a lost update** when two transactions do read-modify-write in Java (compare lab 04, scenario 04). Then fix it three ways: `@Version`, `findForUpdate`, `decrementStock`.
3. **Propagation (97).** Size the pool to 1 (`maximum-pool-size=1`) and call `outerFailsAfterIndependentAudit`. What happens, and why is `REQUIRES_NEW` dangerous on hot paths?
4. **HikariCP (99).** Run `LoadTest` with 4, 10, 32 and 128 threads. Plot p99 against threads. At what point does the pool, not MySQL, become the bottleneck?
5. **Keyset (57).** Rewrite `OrderQueries.keysetPage` with a row constructor `(created_at, id) < (?, ?)`. The test still passes. Run `EXPLAIN ANALYZE` on both forms in lab 05: why is the test not enough to catch the regression?
6. **Outbox (104).** Write a `@Scheduled` relay that publishes to a Kafka topic, partitioned by `aggregate_id`. What guarantees do consumers get about ordering and duplicates?
7. **Saga (105).** Add an inventory-reservation step after payment that can fail. Which steps need compensation now, and in what order? Which is the pivot transaction?
8. **Read replicas (68).** Add an `AbstractRoutingDataSource` that sends `@Transactional(readOnly = true)` to a second Testcontainers MySQL, configured as a replica. Show a stale read, then fix it with `WAIT_FOR_EXECUTED_GTID_SET`.

## Running the app against the compose server

```bash
cd .. && docker compose up -d && cd lab-08-spring-boot
mvn spring-boot:run          # creates schema shop_svc on localhost:3307 and runs Flyway
```
