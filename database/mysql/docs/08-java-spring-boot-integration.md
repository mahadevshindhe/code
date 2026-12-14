# Level 8 – Java and Spring Boot Integration

Topics 90–107. Goal: connect everything from Levels 1–7 to Java code: what the ORM sends to MySQL, how transactions map, and how to design data access across microservices.

Assumed stack: Java 21+, Spring Boot 3.x/4.x, Hibernate 6.x/7.x, MySQL Connector/J, HikariCP. (Lab 08 runs on Boot 4.2.)

---

## 90. JDBC architecture

```
 Application code
      │  java.sql / javax.sql API  (Connection, PreparedStatement, ResultSet, DataSource)
      ▼
 DataSource  ──► Connection pool (HikariCP)
      ▼
 JDBC Driver (Type 4, pure Java: MySQL Connector/J)  ──► MySQL wire protocol over TCP/TLS
      ▼
 MySQL Server
```

**Core interfaces:**

| Interface | Role |
|---|---|
| `DataSource` | Connection factory (pooled); preferred over `DriverManager` |
| `Connection` | A session: transactions, autocommit, isolation, read-only |
| `PreparedStatement` | Parameterized SQL: **prevents SQL injection**, plan and parse reuse |
| `CallableStatement` | Stored procedures |
| `ResultSet` | Cursor over rows |
| `DatabaseMetaData` | Schema introspection |

```java
String sql = "SELECT id, email FROM customer WHERE country = ? ORDER BY id LIMIT ?";
try (Connection c = dataSource.getConnection();
     PreparedStatement ps = c.prepareStatement(sql)) {
    ps.setString(1, "IN");
    ps.setInt(2, 50);
    try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
            long id = rs.getLong("id");
            String email = rs.getString("email");
        }
    }
}   // try-with-resources returns the connection to the pool
```

**Exception handling.** `SQLException` carries `getSQLState()` (portable: `23000` integrity violation, `40001` deadlock / serialization failure) and `getErrorCode()` (MySQL-specific: 1062 duplicate key, 1213 deadlock, 1205 lock wait timeout). Spring translates these into the `DataAccessException` hierarchy (`DuplicateKeyException`, `CannotAcquireLockException`, and so on).

**Spring without JPA:** `JdbcTemplate` / `NamedParameterJdbcTemplate` / `JdbcClient` (Boot 3.2+). Use them for bulk operations, reporting queries and performance-critical paths.

```java
List<CustomerDto> list = jdbcClient.sql("SELECT id, email FROM customer WHERE country = :c")
    .param("c", "IN").query(CustomerDto.class).list();
```

---

## 91. MySQL Connector/J

```xml
<dependency>
  <groupId>com.mysql</groupId>
  <artifactId>mysql-connector-j</artifactId>   <!-- old coordinates mysql:mysql-connector-java are retired -->
  <scope>runtime</scope>
</dependency>
```

Driver class: `com.mysql.cj.jdbc.Driver` (auto-registered).

**Production URL with the important properties:**
```
jdbc:mysql://db.prod:3306/shop
  ?sslMode=VERIFY_IDENTITY
  &connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true   # consistent time handling
  &rewriteBatchedStatements=true          # multi-row batching (topic 58)
  &cachePrepStmts=true&prepStmtCacheSize=250&prepStmtCacheSqlLimit=2048
  &useServerPrepStmts=false               # client-side prepare is usually faster for OLTP; benchmark
  &useLocalSessionState=true              # skip redundant round trips for autocommit/isolation checks
  &elideSetAutoCommits=true
  &connectTimeout=3000&socketTimeout=30000
  &tcpKeepAlive=true
  &characterEncoding=UTF-8
  &allowLoadLocalInfile=false             # security: block LOCAL INFILE abuse
```

**Multi-host URL formats:**
- `jdbc:mysql://h1,h2,h3/shop`: failover (sequential tries).
- `jdbc:mysql:loadbalance://h1,h2/shop`: load balancing.
- `jdbc:mysql:replication://src,rep1,rep2/shop`: `setReadOnly(true)` routes to replicas.
- DNS SRV: `jdbc:mysql+srv://_mysql._tcp.cluster.example.com/shop`.

**Streaming large results** (avoid loading millions of rows into heap): `ps.setFetchSize(Integer.MIN_VALUE)` (row-by-row streaming), or `useCursorFetch=true` with a positive fetch size.

**Pitfalls:** `allowPublicKeyRetrieval=true` + `sslMode=DISABLED` in production; `zeroDateTimeBehavior` surprises with `0000-00-00`; time-zone drift between JVM, driver and server. Set everything to UTC.

---

## 92. Spring Data JPA

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/shop?connectionTimeZone=UTC
    username: shop_app
    password: ${DB_PASSWORD}
  jpa:
    open-in-view: false           # ALWAYS disable: prevents lazy-loading from controllers / long-held connections
    hibernate.ddl-auto: validate  # schema owned by Flyway/Liquibase, never 'update' in prod
    properties:
      hibernate.jdbc.batch_size: 50
      hibernate.order_inserts: true
      hibernate.order_updates: true
      hibernate.default_batch_fetch_size: 50
      hibernate.jdbc.time_zone: UTC
```

```java
public interface OrderRepository extends JpaRepository<Order, Long> {
    // derived query
    List<Order> findByCustomerIdAndStatusOrderByCreatedAtDesc(Long customerId, OrderStatus status);

    // JPQL
    @Query("select o from Order o where o.total > :min and o.createdAt >= :since")
    List<Order> bigOrders(@Param("min") BigDecimal min, @Param("since") Instant since);

    // native SQL (MySQL features: window functions, JSON, hints)
    @Query(value = """
        SELECT * FROM (SELECT o.*, ROW_NUMBER() OVER (PARTITION BY customer_id ORDER BY total DESC) rn
                       FROM orders o) t WHERE rn <= :n""", nativeQuery = true)
    List<Order> topNPerCustomer(@Param("n") int n);

    // projection: fetch only what's needed
    List<OrderSummary> findByStatus(OrderStatus status);   // interface or record projection

    // bulk update: bypasses persistence context
    @Modifying(clearAutomatically = true)
    @Query("update Order o set o.status = 'CANCELLED' where o.status = 'NEW' and o.createdAt < :cutoff")
    int cancelStale(@Param("cutoff") Instant cutoff);

    // keyset scrolling (topic 57)
    Window<Order> findFirst20ByCustomerIdOrderByCreatedAtDescIdDesc(Long customerId, ScrollPosition pos);
}
public record OrderSummary(Long id, BigDecimal total, OrderStatus status) {}
```

**Architect's view.** Spring Data JPA is excellent for aggregate CRUD and simple queries. For reporting and bulk paths, drop down to native SQL, `JdbcClient` or jOOQ. Always look at the SQL that is actually generated.

---

## 93. Hibernate ORM

**Core concepts:**
- **Persistence context** (first-level cache): one per transaction or `EntityManager`; it guarantees one Java object per row identity.
- **Entity states:** transient → `persist` → **managed** → commit or close → **detached** → `merge` → managed; `remove` → removed.
- **Dirty checking:** at flush time Hibernate compares managed entities with their load-time snapshot and issues `UPDATE`s. **You don't call `save()` for managed entities.**
- **Flush modes:** `AUTO` (before queries that touch dirty tables, and at commit), `COMMIT`.
- **Write-behind:** SQL runs at flush, not at `persist()`, so constraint errors surface at flush or commit.

```java
@Entity
@Table(name = "orders")
public class Order {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)   // AUTO_INCREMENT (no insert batching!)
    private Long id;

    @Enumerated(EnumType.STRING)          // never ORDINAL
    private OrderStatus status;

    @Column(precision = 12, scale = 2)
    private BigDecimal total;

    private Instant createdAt;

    @Version private int version;         // optimistic locking (topic 100)

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> metadata; // MySQL JSON column
}
```

**ID strategy on MySQL:**

| Strategy | MySQL behaviour | Batching |
|---|---|---|
| `IDENTITY` | AUTO_INCREMENT | ❌ no JDBC insert batching |
| `SEQUENCE` | MySQL has no sequences → falls back to a table | ✅ but contention on the table |
| `TABLE` | Hi/lo from a table | ✅, scales poorly |
| App-generated UUIDv7 / TSID (`@UuidGenerator(style = TIME)` in Hibernate 6.5+, or the hypersistence-tsid library) | Store as `BINARY(16)` or `BIGINT` | ✅ best for batch and distributed systems |

**Useful tools:** `hibernate.generate_statistics`, `org.hibernate.SQL` logging (dev only), `StatelessSession` for bulk jobs, `@BatchSize`, `@DynamicUpdate` (updates only changed columns, which helps wide tables).

---

## 94. Entity relationships

```java
@Entity
public class Order {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)     // default is EAGER → override!
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    // helper keeps both sides in sync
    public void addItem(OrderItem i) { items.add(i); i.setOrder(this); }
    public void removeItem(OrderItem i) { items.remove(i); i.setOrder(null); }
}

@Entity
public class OrderItem {
    @EmbeddedId private OrderItemId id;                       // composite PK (order_id, product_id)
    @MapsId("orderId")   @ManyToOne(fetch = FetchType.LAZY) private Order order;
    @MapsId("productId") @ManyToOne(fetch = FetchType.LAZY) private Product product;
    private int quantity;
    private BigDecimal unitPrice;
}
```

**Mapping guidance:**

| Relationship | Recommendation |
|---|---|
| `@ManyToOne` | Always `LAZY`. This is the FK side and the owner |
| `@OneToMany` | `mappedBy` (bidirectional) on the parent. **Avoid unidirectional `@OneToMany` without `@JoinColumn`**: it creates a join table and extra statements |
| `@OneToOne` | Share the PK with `@MapsId`. Lazy loading on the non-owning side doesn't work without bytecode enhancement |
| `@ManyToMany` | Use a `Set`, not a `List`. **Prefer an explicit join entity** once the link has attributes (quantity, date) |
| Cascade | Only within an aggregate (Order → items), **never** to shared entities (Order → Customer) |
| `orphanRemoval` | For true composition (an item cannot exist without its order) |

**Pitfalls:** `equals`/`hashCode` based on a generated id (it breaks Sets before persist; use the business key, or the id with a constant hashCode); `toString` or JSON serialization touching lazy collections (N+1 or `LazyInitializationException`). **Don't expose entities in REST APIs; map to DTOs.**

---

## 95. Lazy vs eager loading

| | LAZY | EAGER |
|---|---|---|
| When loaded | On first access (proxy or collection wrapper) | Immediately with the owner |
| JPA defaults | `@OneToMany`, `@ManyToMany` | `@ManyToOne`, `@OneToOne` ⚠ |
| Risk | `LazyInitializationException` outside a transaction; N+1 | Loads huge graphs; N+1 *anyway* with JPQL; can't be turned off per query |

**Rule:** map **everything as LAZY**, then fetch **per use case**:

```java
// Use case A: order details page needs items + products
@EntityGraph(attributePaths = {"items", "items.product"})
Optional<Order> findWithItemsById(Long id);

// Use case B: order list needs only summary → DTO projection, no entities at all
@Query("select new com.shop.OrderRow(o.id, o.total, c.email) from Order o join o.customer c where o.status = :s")
List<OrderRow> listRows(@Param("s") OrderStatus s);
```

**`LazyInitializationException` fixes:** fetch what you need inside the transactional service method (entity graph, fetch join, DTO). **Not** `open-in-view=true` (that holds a connection for the whole HTTP request) and **not** `hibernate.enable_lazy_load_no_trans` (it opens a new connection per lazy load).

---

## 96. Transaction management with @Transactional

```java
@Service
public class OrderService {
    @Transactional                                    // REQUIRED, default isolation, rollback on RuntimeException
    public Long placeOrder(PlaceOrder cmd) {
        Product p = productRepo.findById(cmd.productId()).orElseThrow();
        int updated = productRepo.decrementStock(p.getId(), cmd.qty());   // conditional UPDATE
        if (updated == 0) throw new OutOfStockException();                // runtime → rollback
        Order o = new Order(cmd.customerId());
        o.addItem(new OrderItem(p, cmd.qty()));
        return orderRepo.save(o).getId();
    }

    @Transactional(readOnly = true)                   // hint: no dirty checking/flush; JDBC read-only; replica routing
    public OrderDto get(Long id) { ... }

    @Transactional(rollbackFor = Exception.class, timeout = 5)
    public void importFile(Path file) throws IOException { ... }
}
```

**How it works.** A Spring AOP proxy wraps the bean. On entry the `PlatformTransactionManager` (`JpaTransactionManager`) gets a connection from Hikari, calls `setAutoCommit(false)` and binds the connection to the thread. On exit it commits, or rolls back.

**Classic pitfalls:**

| Pitfall | Effect | Fix |
|---|---|---|
| **Self-invocation** (`this.inner()` inside the same bean) | Annotation ignored (bypasses the proxy) | Move it to another bean, or use `TransactionTemplate` |
| Annotation on a `private` method | Ignored | Make it public (or protected with class-based proxies) |
| **Checked exception** thrown | **Commits** by default! | `rollbackFor = Exception.class` |
| Catching an exception inside and continuing | Transaction marked rollback-only → `UnexpectedRollbackException` at commit | Don't swallow; or use `REQUIRES_NEW` for independent work |
| Remote HTTP or Kafka call inside a transaction | Connection held, locks held, purge blocked; the call isn't rolled back | Call outside the transaction; use the outbox (topic 104) |
| `@Transactional` on a controller | Transactions too wide | Put it on the service layer |
| `@Async` / new thread | The new thread has no transaction context | Start a transaction in the async method |

**Programmatic alternative:**
```java
transactionTemplate.execute(status -> { ...; return result; });
```

---

## 97. Transaction propagation

| Propagation | If a transaction exists | If none | Typical use |
|---|---|---|---|
| **REQUIRED** (default) | Join it | Create a new one | Normal service methods |
| **REQUIRES_NEW** | **Suspend** it, run in a new independent transaction (**a second connection**) | Create a new one | Audit logs and outbox that must persist even if the outer transaction rolls back; ID allocation |
| **NESTED** | Savepoint inside the current transaction (JDBC savepoints; works with `DataSourceTransactionManager`; limited with JPA) | Create a new one | Partial rollback of a sub-step |
| **SUPPORTS** | Join it | Run without a transaction | Read helpers |
| **MANDATORY** | Join it | **Throw** | Enforce "must be called within a transaction" (repositories, domain services) |
| **NOT_SUPPORTED** | Suspend it, run without a transaction | Run without | Long reads, calls that shouldn't hold locks |
| **NEVER** | **Throw** | Run without | Assert no transaction (for example before a remote call) |

```java
@Service
class AuditService {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String event) { auditRepo.save(new Audit(event)); }   // survives outer rollback
}
```

**Pitfalls:**
- `REQUIRES_NEW` **needs two connections at once**. Under load, every thread holds one connection and waits for a second, which can **deadlock the pool**. Size the pool for it, or avoid the pattern on hot paths.
- The inner `REQUIRES_NEW` transaction cannot see the outer transaction's uncommitted rows, and can **block on its locks** (a self-deadlock in the app).
- A `REQUIRED` inner method that throws marks the shared transaction rollback-only, even if the outer method catches the exception.

---

## 98. Transaction isolation configuration

```java
@Transactional(isolation = Isolation.READ_COMMITTED)
public void transfer(...) { ... }

@Transactional(isolation = Isolation.SERIALIZABLE, timeout = 3)
public void allocateSeat(...) { ... }
```

Global defaults:
```yaml
spring.datasource.hikari.transaction-isolation: TRANSACTION_READ_COMMITTED   # pool-wide default
```
```ini
# server-wide
transaction_isolation = READ-COMMITTED
```

**How it maps.** Spring calls `Connection.setTransactionIsolation()` before the transaction and restores it afterwards. Connector/J sends `SET SESSION TRANSACTION ISOLATION LEVEL ...`. Use `useLocalSessionState=true` to skip redundant round trips.

**Notes:**
- With `JpaTransactionManager`, a custom isolation requires `HibernateJpaDialect` (the default in Boot). It works, but changing isolation per transaction costs extra statements. **Prefer one default level for the pool**, and override rarely.
- Isolation is ignored when **joining** an existing transaction (`REQUIRED` inside an outer one), unless `validateExistingTransaction` is enabled.
- **Choosing:** RC plus optimistic locking for most OLTP microservices; RR (the MySQL default) when you need stable multi-read snapshots inside one transaction; SERIALIZABLE only for small, critical sections. Correctness for "read then write" comes from **locks or version checks**, not from raising isolation (see topic 41 on lost updates).

---

## 99. HikariCP connection pooling

Spring Boot's default pool.

```yaml
spring:
  datasource:
    hikari:
      pool-name: shop-pool
      maximum-pool-size: 20          # start ~ (cores*2)+spindles on the DB side; budget across all pods
      minimum-idle: 20               # = max → fixed-size pool (recommended by Hikari)
      connection-timeout: 3000       # ms to wait for a connection before failing (fail fast)
      max-lifetime: 1740000          # 29 min: < MySQL wait_timeout (8h default) AND < LB/proxy idle timeout
      keepalive-time: 300000         # 5 min ping on idle connections (keeps NAT/LB from dropping them)
      idle-timeout: 600000           # only matters if minimum-idle < maximum
      leak-detection-threshold: 20000 # log stack trace if a connection is held > 20s
      auto-commit: true
      data-source-properties:
        cachePrepStmts: true
        prepStmtCacheSize: 250
        prepStmtCacheSqlLimit: 2048
        useLocalSessionState: true
        rewriteBatchedStatements: true
```

**Sizing in practice:**
```
total_connections = pods × maximum-pool-size (+ batch jobs + migrations + admin)
must be  < max_connections × 0.8   (and the DB's CPU can only run ~cores queries at once)
```
Little's Law: `pool size ≈ throughput (req/s) × average DB time held per request (s)`. For example 500 req/s × 0.02 s = 10 connections. If you need far more than this, the problem is usually transactions held too long, not the pool size.

**Monitoring:** Micrometer exposes `hikaricp.connections.active`, `.idle`, `.pending`, `.timeout`, `.usage`, `.acquire`. Alert when `pending > 0` persists, or when timeouts increase.

**Errors:**
- `Connection is not available, request timed out after 3000ms`: the pool is exhausted (slow queries, long transactions, leaks, `REQUIRES_NEW` nesting, too small a pool).
- `Communications link failure` / `The last packet successfully received...`: the connection was killed by `wait_timeout`, a firewall or a failover. Lower `max-lifetime` and set `keepalive-time`.

---

## 100. Optimistic locking with @Version

```java
@Entity
public class Product {
    @Id private Long id;
    private int stock;
    @Version private long version;     // or Instant/Timestamp (less safe)
}
```

Hibernate generates:
```sql
UPDATE product SET stock = ?, version = 6 WHERE id = ? AND version = 5;
-- 0 rows updated → OptimisticLockException → Spring: ObjectOptimisticLockingFailureException
```

**Retry pattern:**
```java
@Retryable(retryFor = ObjectOptimisticLockingFailureException.class,
           maxAttempts = 3, backoff = @Backoff(delay = 50, multiplier = 2))
@Transactional
public void reserve(long productId, int qty) {
    Product p = repo.findById(productId).orElseThrow();
    if (p.getStock() < qty) throw new OutOfStockException();
    p.setStock(p.getStock() - qty);
}   // the retry must re-run the WHOLE transaction (the retry proxy sits outside the transaction proxy)
```
(Put `@EnableRetry` on a config class. Spring Framework 7 has built-in `@Retryable` resilience support.)

**Long conversations / REST:** send the `version` to the client (an ETag or a field). The client sends it back on `PUT` (`If-Match`). Compare it with the current version, or set it on the entity before merge, and return **409 Conflict** or **412 Precondition Failed** on a mismatch. This prevents lost updates between two users editing the same record.

**Use when** contention is low to moderate. Under heavy contention on one row, retries snowball. Switch to a pessimistic lock or an atomic SQL update there.

`OPTIMISTIC_FORCE_INCREMENT`: bumps the aggregate root's version when only children changed, so concurrent edits to an order's items conflict at the order level.

---

## 101. Pessimistic locking

```java
public interface ProductRepository extends JpaRepository<Product, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)                        // SELECT ... FOR UPDATE
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_READ)                         // SELECT ... FOR SHARE
    Optional<Product> findWithShareLockById(Long id);
}
```

**Hibernate lock-timeout mapping on MySQL:**
- Lock timeout `0` → `FOR UPDATE NOWAIT` (fail immediately)
- `-2` (`LockOptions.SKIP_LOCKED`) → `FOR UPDATE SKIP LOCKED`
- ⚠ **Any positive value, such as the `3000` above, is ignored.** Hibernate emits a plain `FOR UPDATE`, and InnoDB waits for the session's `innodb_lock_wait_timeout` (default **50 s**, which is too long). Lower that per session or globally to around 5 s. Lab 08's `LockingStrategiesTest` measures this: a 3000 ms hint still waited 5 s.

**Job queue with SKIP LOCKED (multiple workers, no double processing):**
```java
@Query(value = """
    SELECT * FROM outbox_event WHERE status = 'NEW' ORDER BY id LIMIT :n
    FOR UPDATE SKIP LOCKED""", nativeQuery = true)
List<OutboxEvent> lockBatch(@Param("n") int n);
```

**Rules:** lock **inside a short transaction**; always lock **in a consistent order** (sort ids) to avoid deadlocks; make sure the locking query uses an **index** (otherwise you lock the scanned rows, topic 46); handle `PessimisticLockingFailureException` and `CannotAcquireLockException` with a retry.

**Simplest of all**, often enough: an atomic conditional update with no explicit lock.
```java
@Modifying @Query("update Product p set p.stock = p.stock - :q where p.id = :id and p.stock >= :q")
int decrementStock(@Param("id") Long id, @Param("q") int q);
```

---

## 102. Flyway and Liquibase

Both version the schema as code, apply pending migrations in order, and record history in a table.

| | **Flyway** | **Liquibase** |
|---|---|---|
| Format | Plain SQL (`V3__add_channel.sql`) + Java migrations | XML/YAML/JSON/SQL changelogs with changesets |
| Philosophy | Simple, SQL-first | DB-agnostic abstraction, richer tooling |
| Rollback | Undo migrations (paid) / write forward fixes | Built-in `rollback` blocks |
| History table | `flyway_schema_history` | `DATABASECHANGELOG` + `DATABASECHANGELOGLOCK` |
| Best for | Teams that write SQL; MySQL-specific features | Multi-DB products, generated diffs |

**Flyway with Spring Boot:**
```
src/main/resources/db/migration/
  V1__init_schema.sql
  V2__add_order_indexes.sql
  V3__add_orders_channel.sql
  R__views.sql                  # repeatable: re-applied when the checksum changes
```
```yaml
spring:
  flyway:
    enabled: true
    user: shop_migrator          # DDL privileges (topic 80); app runs as shop_app
    password: ${MIGRATOR_PASSWORD}
    baseline-on-migrate: true    # for adopting an existing DB
    validate-on-migrate: true
  jpa.hibernate.ddl-auto: validate
```
```sql
-- V3__add_orders_channel.sql
SET SESSION lock_wait_timeout = 5;
ALTER TABLE orders ADD COLUMN channel VARCHAR(20) NULL, ALGORITHM=INSTANT;
```

**Production rules:**
- **Never edit an applied migration** (the checksum fails validation). Write a new one.
- Migrations must be **backward compatible** with the running app version (expand/contract, topic 88).
- MySQL DDL is **non-transactional**: a migration that fails halfway leaves a partial state. Keep **one DDL statement per migration** where you can.
- Large-table changes: run gh-ost or pt-osc outside Flyway (or through a Flyway callback), and record the change as a migration.
- Run migrations as a **separate deployment step** (a Kubernetes Job or init container), not by every pod at startup.

---

## 103. Database-per-service pattern

**Concept.** Each microservice **owns its data**: a private schema or instance. Other services access the data **only through the owner's API or events**, never by querying its tables directly.

```
 Order Service ──► orders_db        Inventory Service ──► inventory_db
       │                                    ▲
       └──── OrderPlaced event (Kafka) ─────┘      no cross-DB joins / FKs / shared tables
```

| Pros | Cons |
|---|---|
| Independent deploys and schema changes | No cross-service joins or ACID transactions |
| Independent scaling and technology choice | Data duplication (read models), eventual consistency |
| Failure isolation, clear ownership | Distributed transactions require sagas (topic 105) |

**Isolation options on MySQL (cheapest to strongest):**
1. Private **tables** in a shared schema: a weak boundary, enforced by convention.
2. A private **schema** per service on a shared server, plus a dedicated DB user with grants only on that schema. **A common, pragmatic choice.**
3. A private **server or cluster** per service: the strongest isolation, the highest cost and operational load.

**Querying across services:** API composition (an aggregator calls several services), or **CQRS read models** built from events (topic 106).

**Anti-pattern:** a "shared database integration", where service B reads service A's tables. It couples deployments and schemas, and becomes a distributed monolith.

---

## 104. Outbox pattern

**Problem (dual write).** Saving to MySQL **and** publishing to Kafka are two systems with no shared transaction.
- Commit the DB, then the publish fails: the event is lost.
- Publish, then the DB rollback: a phantom event.

**Solution.** Write the event to an **outbox table in the same local transaction** as the business change. A separate relay publishes it.

```sql
CREATE TABLE outbox_event (
  id             BINARY(16)   PRIMARY KEY,          -- UUIDv7 (also the idempotency key for consumers)
  aggregate_type VARCHAR(50)  NOT NULL,
  aggregate_id   VARCHAR(64)  NOT NULL,
  event_type     VARCHAR(100) NOT NULL,
  payload        JSON         NOT NULL,
  created_at     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
  published_at   DATETIME(6)  NULL,
  INDEX idx_outbox_unpublished (published_at, created_at)
);
```

```java
@Transactional
public Long placeOrder(PlaceOrder cmd) {
    Order o = orderRepo.save(new Order(...));
    outboxRepo.save(OutboxEvent.of("Order", o.getId(), "OrderPlaced", toJson(o)));   // same TX
    return o.getId();
}
```

**Relay options:**

| Relay | How | Notes |
|---|---|---|
| **Polling publisher** | A scheduled job runs `SELECT ... FOR UPDATE SKIP LOCKED LIMIT 100` → send to Kafka → mark published | Simple; adds latency and polling load |
| **CDC (Debezium MySQL connector + Outbox Event Router SMT)** | Reads the outbox inserts from the **binlog** | Low latency, no polling; needs Kafka Connect |
| Spring Modulith event publication registry | Built-in outbox-style table for application events | Easy for modular monoliths |

**Guarantees:** **at-least-once** delivery. Consumers must be **idempotent**: store processed event ids in an `inbox`/`processed_event` table, inserted in the same transaction as the consumer's change (unique key on `event_id`). Order is preserved **per aggregate** if you partition Kafka by `aggregate_id`. Purge published rows periodically, or use partitions (topic 76).

---

## 105. Saga and distributed transactions

**Why not 2PC/XA?** MySQL supports XA (`XA START/END/PREPARE/COMMIT`), and Java has JTA (Atomikos, Narayana). But XA blocks on coordinator failure, holds locks across network calls, couples availability, and isn't supported by Kafka or most modern services. Avoid it in microservices.

**Saga.** A sequence of **local transactions**. Each step publishes an event or triggers the next. On failure, run **compensating transactions** to undo the earlier steps semantically.

```
 PlaceOrder saga
 1. Order Service:     create order (PENDING)               compensate: cancel order
 2. Payment Service:   charge card                          compensate: refund
 3. Inventory Service: reserve stock   ✗ fails
    → refund payment → cancel order  (status REJECTED)
```

| Style | How | Pros | Cons |
|---|---|---|---|
| **Choreography** | Services react to each other's events | Loose coupling, no central component | Flow is implicit and hard to trace; cyclic dependencies |
| **Orchestration** | A saga orchestrator (state machine) sends commands and handles replies | Explicit flow, easier error handling and monitoring | Orchestrator logic centralization |

Tools: **Temporal** / Cadence (durable workflows), Axon, Eventuate Tram, Camunda; or a hand-rolled orchestrator with a `saga_instance` state table in MySQL plus outbox and inbox.

**Design rules:**
- Every step and compensation is **idempotent** and **retryable**.
- Use **semantic locks** (status = `PENDING`) so other operations know the data is in flight. A saga has no isolation (ACD, not ACID).
- Order the steps so the hardest-to-compensate step comes last (the "pivot transaction"). Steps after it must be retryable until they succeed.
- Each local step uses outbox plus MySQL ACID for reliability.
- Plan timeouts and human escalation for stuck sagas.

---

## 106. CQRS and read models

**Concept.** Command Query Responsibility Segregation: separate the **write model** (normalized, enforces invariants, MySQL OLTP) from one or more **read models**, which are denormalized and shaped per query or screen.

```
 Commands ──► Write model (MySQL, 3NF, aggregates)
                   │ outbox / binlog CDC (Debezium)
                   ▼
              Event stream (Kafka)
          ┌────────┼───────────────┐
          ▼        ▼               ▼
  MySQL read tables  Elasticsearch   Redis
  (order_summary_view) (search)      (counters)
          ▲
 Queries ─┘
```

**Levels of CQRS (from simple to complex):**
1. **Same DB, separate read paths**: DTO projections, views, summary tables (topic 19). Often enough.
2. **Read replicas** for queries (topic 68).
3. **Separate read store** updated from events or CDC: eventual consistency, independently scalable and optimized.
4. Plus **event sourcing**: the write model *is* the event log, and state is rebuilt from events (a much bigger commitment).

**Projection example (MySQL read model):**
```java
@KafkaListener(topics = "order-events")
@Transactional
public void on(OrderPlaced e) {
    if (!inbox.markProcessed(e.eventId())) return;                 // idempotency
    jdbc.update("""
        INSERT INTO customer_order_stats (customer_id, order_count, total_spent, last_order_at)
        VALUES (?, 1, ?, ?) AS new
        ON DUPLICATE KEY UPDATE order_count = customer_order_stats.order_count + 1,
                                total_spent = customer_order_stats.total_spent + new.total_spent,
                                last_order_at = GREATEST(customer_order_stats.last_order_at, new.last_order_at)""",
        e.customerId(), e.total(), e.at());
}
```

**Trade-offs:** eventual consistency (the UI must tolerate lag; read-your-writes tricks), more moving parts, and projections that must be **rebuildable** (replay events or re-snapshot from the source). Use CQRS where read and write shapes or scales truly differ, not everywhere.

---

## 107. Testcontainers for MySQL integration testing

**Why:** H2 "MySQL mode" lies: different SQL, locking, JSON, window functions, collations and DDL behaviour. Test against **the real MySQL version you run in production**, in a throwaway Docker container.

```xml
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-testcontainers</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>mysql</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope></dependency>
```

```java
@SpringBootTest
@Testcontainers
class OrderServiceIT {

    @Container
    @ServiceConnection                                     // Boot 3.1+: auto-wires spring.datasource.*
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("shop")
            .withCommand("--transaction-isolation=READ-COMMITTED");   // match prod config

    @Autowired OrderService orderService;
    @Autowired ProductRepository productRepo;

    @Test
    void concurrentOrdersNeverOversell() throws Exception {
        long pid = productRepo.save(new Product("SKU-1", 10)).getId();

        try (var pool = Executors.newFixedThreadPool(20)) {
            var futures = IntStream.range(0, 50)
                .mapToObj(i -> pool.submit(() -> {
                    try { orderService.placeOrder(new PlaceOrder(1L, pid, 1)); return true; }
                    catch (OutOfStockException e) { return false; }
                })).toList();
            long ok = futures.stream().filter(f -> { try { return f.get(); } catch (Exception e) { return false; } }).count();
            assertThat(ok).isEqualTo(10);
        }
        assertThat(productRepo.findById(pid).orElseThrow().getStock()).isZero();
    }
}
```

**Practices:**
- Flyway migrations run against the container automatically, so **your migrations are tested too**.
- Repository slice tests: `@DataJpaTest` + `@AutoConfigureTestDatabase(replace = NONE)` + the container.
- **Speed:** reuse a singleton container across test classes (a static base class, or `withReuse(true)` locally); clean data between tests (truncate tables, or `@Transactional` rollback, though rollback hides commit-time behaviour).
- Test what only a real DB can show: constraint violations, deadlock and retry paths, optimistic lock conflicts, query plans (assert `EXPLAIN` uses an index), JSON queries, and N+1 (count statements).
- Local dev: Spring Boot `TestcontainersConfiguration` + `SpringApplication.from(App::main).with(...)` runs the app against a container (`./mvnw spring-boot:test-run`), or use Docker Compose support (`spring-boot-docker-compose`).
- CI needs Docker (or Testcontainers Cloud).

---

## Next step

Hands-on labs: [`../labs/`](../labs/README.md). Lab 08 covers this level with Spring Boot 4 and Testcontainers.
