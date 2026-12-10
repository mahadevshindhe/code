# 1. JPA Architecture and the Persistence Context

[← Index](README.md) · [Next: Mapping →](02-jpa-mapping.md)

## 1.1 Spec vs provider

| Layer | Examples | Role |
|-------|----------|------|
| Specification | Jakarta Persistence 3.1 (EE 10), 3.2 (EE 11) | Interfaces and annotations in `jakarta.persistence.*` |
| Provider | Hibernate ORM 6/7, EclipseLink 4, OpenJPA | Implements the spec, generates SQL, adds extensions |
| Integration | Spring Data JPA, Jakarta Data, app server (WildFly, Open Liberty, Payara) | Repositories, transaction wiring, bootstrapping |

**Architect's view:** code to the spec where you can. Take provider extensions (Hibernate `@BatchSize`, `@NaturalId`, `@Formula`, filters, multi-tenancy) on purpose and record them, because they tie you to that provider.

### What's new in JPA 3.2 (Jakarta EE 11)

- `PersistenceConfiguration`: programmatic bootstrap with no `persistence.xml`.
- `EntityManagerFactory.runInTransaction(...)` / `callInTransaction(...)`.
- JPQL: `UNION`, `INTERSECT`, `EXCEPT`, `||` concatenation, `CAST`, `LEFT`, `RIGHT`, `REPLACE`, `ID(e)`, `VERSION(e)`.
- `FindOption` / `LockOption` / `RefreshOption` for `find`, `lock`, `refresh`.
- Java records as embeddables. `@EnumeratedValue` for custom enum column values.
- `java.util.Date` / `Calendar` temporal mappings are deprecated. Use `java.time`.

## 1.2 Core objects

```
Persistence / container
        │ creates (expensive, once per persistence unit, thread-safe)
        ▼
EntityManagerFactory ──────► second-level cache, metamodel, connection provider
        │ creates (cheap, NOT thread-safe)
        ▼
EntityManager ─────────────► persistence context (first-level cache + unit of work)
        │
        ├── EntityTransaction   (RESOURCE_LOCAL)
        └── joins JTA transaction (JTA)
```

| Object | Thread-safe | Lifetime | Notes |
|--------|-------------|----------|-------|
| `EntityManagerFactory` | Yes | Application | Create once. Building it is costly (metamodel, SQL generation). |
| `EntityManager` | **No** | One request / transaction | Never share between threads. Container-injected EMs are thread-safe **proxies** that route to the current transaction's EM. |
| `EntityTransaction` | No | One local transaction | Only for `RESOURCE_LOCAL`. |

### Transaction types (`persistence.xml`)

```xml
<persistence-unit name="orders" transaction-type="JTA">
    <jta-data-source>java:/jdbc/OrdersDS</jta-data-source>
    <properties>
        <property name="jakarta.persistence.schema-generation.database.action" value="none"/>
        <property name="hibernate.jdbc.batch_size" value="50"/>
    </properties>
</persistence-unit>
```

- **`JTA`**: the EM joins the container's (or a standalone TM's) transaction. Use it in Jakarta EE, and in Spring when several resources must commit atomically.
- **`RESOURCE_LOCAL`**: the EM manages a JDBC transaction itself through `em.getTransaction()`. Spring's `JpaTransactionManager` uses this mode. It is the default for Spring Boot.

## 1.3 Container-managed vs application-managed EM

| | Container-managed | Application-managed |
|---|---|---|
| Obtained by | `@PersistenceContext EntityManager em` | `emf.createEntityManager()` |
| Closed by | Container | You (`try-with-resources` from JPA 3.1, `EntityManager` is `AutoCloseable`) |
| Context type | Transaction-scoped (default) or Extended | Extended (lives until closed) |
| Typical use | Services in EE / Spring | Batch jobs, tests, desktop, custom frameworks |

### Transaction-scoped vs extended persistence context

- **Transaction-scoped** (default): the context is created when the transaction starts and closes when it ends. Entities become **detached** after commit.
- **Extended** (`@PersistenceContext(type = EXTENDED)`, only in `@Stateful` EJBs): the context outlives transactions and keeps entities managed across several requests in a conversation. It is powerful, but it is a memory and consistency risk. Avoid it in stateless and REST architectures.

## 1.4 Entity lifecycle

```
               new Order()
                   │
                   ▼
              ┌─────────┐   persist()    ┌──────────┐   remove()   ┌─────────┐
              │   NEW   │──────────────► │ MANAGED  │─────────────►│ REMOVED │
              │(transient)              └──────────┘◄─────────────└─────────┘
              └─────────┘                  │    ▲      persist()        │
                                 detach()/ │    │ merge()               │ flush/commit
                                 clear()/  │    │ (returns a NEW        ▼
                                 close()/  ▼    │  managed copy)     DELETE row
                                 commit ┌──────────┐
                                        │ DETACHED │
                                        └──────────┘
```

| Operation | On NEW | On MANAGED | On DETACHED | On REMOVED |
|-----------|--------|------------|-------------|------------|
| `persist` | → MANAGED, INSERT at flush | ignored (cascades) | `EntityExistsException` (maybe at flush) | → MANAGED |
| `merge` | copies into a new managed instance | ignored (cascades) | copies state onto the managed instance, **returns it** | `IllegalArgumentException` |
| `remove` | ignored | → REMOVED, DELETE at flush | `IllegalArgumentException` | ignored |
| `refresh` | `IllegalArgumentException` | reloads from DB | `IllegalArgumentException` | `IllegalArgumentException` |

**`merge` trap:** it returns a *different* instance. Keep using the return value:

```java
Order managed = em.merge(detachedOrder);   // use `managed` from here on
managed.addLine(line);                     // tracked
detachedOrder.addLine(line);               // NOT tracked
```

## 1.5 The persistence context: identity map + unit of work

1. **Identity map / first-level cache**: within one context, `em.find(Order.class, 1L)` returns **the same Java instance** every time. A second `find` with the same id does not hit the database. JPQL queries still go to the database, but the provider resolves the returned rows to the existing instances.
2. **Unit of work / write-behind**: changes are queued and sent at **flush**. The provider orders statements to respect FK constraints (in Hibernate: inserts, then updates, then collection changes, then deletes).
3. **Automatic dirty checking**: at flush, the provider compares each managed entity with its loaded snapshot, or uses bytecode-enhanced dirty tracking, and issues UPDATEs. You do **not** need `save()` / `merge()` for managed entities.

```java
@Transactional
public void rename(long id, String name) {
    Customer c = em.find(Customer.class, id);
    c.setName(name);           // no save() needed: dirty checking issues the UPDATE
}
```

### Flush

| `FlushModeType` | Behavior |
|-----------------|----------|
| `AUTO` (default) | Flush before commit **and** before any query whose result could be affected by pending changes |
| `COMMIT` | Flush only at commit. Queries may see stale data, and it can speed up read-heavy transactions. |

Explicit `em.flush()` is useful to:
- surface constraint violations at a known point (for example, to translate them to a domain error),
- make generated values visible before a native query or JDBC call in the same transaction,
- in batch loops: `flush(); clear();` every N rows to bound memory.

Flushing is **not** committing. The SQL runs inside the open transaction and can still roll back.

## 1.6 Proxies and lazy loading

- `em.getReference(Order.class, id)` returns an uninitialized **proxy** without a SELECT. Use it to set FKs cheaply: `line.setOrder(em.getReference(Order.class, orderId))`.
- LAZY associations are proxies (to-one) or persistent collections (to-many) that load on first access.
- Accessing them **after the context closes** throws `LazyInitializationException` (Hibernate). Fix the fetch plan for that use case. Do not "fix" it with Open Session in View or EAGER everywhere (see [05](05-jpa-performance-and-pitfalls.md)).
- `PersistenceUnitUtil.isLoaded(entity, "lines")` checks initialization without triggering it.

## 1.7 Bootstrapping options

| Environment | How |
|-------------|-----|
| Jakarta EE server | `persistence.xml` + `@PersistenceContext`. The container provides JTA and the data source. |
| Spring Boot | `spring-boot-starter-data-jpa`. Auto-configures `LocalContainerEntityManagerFactoryBean`, `JpaTransactionManager`, Hikari. |
| Plain Java SE | `Persistence.createEntityManagerFactory("pu")`, or `new PersistenceConfiguration("pu")...createEntityManagerFactory()` in JPA 3.2 |
| Quarkus | Hibernate ORM extension, build-time metamodel. Narayana JTA is built in. |

```java
// JPA 3.2, Java SE, no XML
EntityManagerFactory emf = new PersistenceConfiguration("orders")
        .nonJtaDataSource("java:comp/env/jdbc/orders")
        .managedClass(Order.class)
        .managedClass(OrderLine.class)
        .property(PersistenceConfiguration.LOCK_TIMEOUT, 5000)
        .createEntityManagerFactory();

emf.runInTransaction(em -> em.persist(new Order(...)));
```

## 1.8 Architect takeaways

- One EMF per database or persistence unit. Treat the EM as request-scoped and transaction-bound.
- Rely on dirty checking. Calling `save()` on a managed entity is noise, and `merge()` on one is a wasted copy.
- Decide **where the transaction boundary is** (normally the application service). That also decides where lazy loading is allowed.
- Keep entities out of API contracts. Map them to DTOs at the boundary, so you do not serialize lazy proxies and leak the schema.
