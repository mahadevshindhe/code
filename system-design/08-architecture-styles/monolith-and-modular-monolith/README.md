# Monolith and Modular Monolith

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A **monolith** is one deployable unit: one codebase, one build artifact, one process (often scaled to several identical instances), usually one database. Every feature ships together.

A **modular monolith** is still one deployable unit, but the code inside is split into **modules with enforced boundaries**. Each module owns its data and exposes a small public API. Other modules may call only that API, or react to its events.

```mermaid
flowchart LR
    subgraph BBOM["Big ball of mud"]
        direction TB
        A1[Orders] <--> B1[Inventory]
        B1 <--> C1[Billing]
        C1 <--> A1
        A1 <--> D1[(Shared tables)]
        B1 <--> D1
        C1 <--> D1
    end
    subgraph MM["Modular monolith"]
        direction TB
        A2["Orders<br/>api | internal"] -->|"public API"| B2["Inventory<br/>api | internal"]
        A2 -.->|"OrderPlaced event"| C2["Billing<br/>api | internal"]
        A2 --> DA[("orders schema")]
        B2 --> DB[("inventory schema")]
        C2 --> DC[("billing schema")]
    end
```

The difference is not the number of processes, it is **coupling**. A monolith with clear modules is easier to change than microservices with a shared database.

### Three shapes of "one deployable"

| Shape | Inside | Typical outcome |
|---|---|---|
| **Unstructured monolith** | Packages by technical layer (`controller`, `service`, `repository`) across the whole app | Every change touches everything; becomes a big ball of mud |
| **Modular monolith** | Packages by business capability, each with `api` and `internal` parts; boundaries checked in tests | Teams work in parallel; a module can later be extracted |
| **Distributed monolith** | Several services that must be deployed together and share a database | The costs of microservices with none of the benefits |

### What a module owns

| Owns | Rule |
|---|---|
| **Code** | Only classes in its `api` (or root) package are visible to other modules |
| **Data** | Its own tables or schema. No other module reads or writes them |
| **Events** | It publishes facts about itself; others subscribe |
| **Tests** | It can be started and tested alone, with neighbours mocked |

## 2. Why It Matters for an Architect

- **It is the right default for most new systems.** One deploy, one transaction, one place to debug, and in-process calls instead of network calls. Most teams do not yet know their domain well enough to draw service boundaries.
- **Boundaries are cheap to move inside a monolith** and expensive across services. Getting them wrong in a modular monolith costs a refactoring; getting them wrong in microservices costs a migration.
- **It keeps the option to split.** If a module has its own data, talks through an API and events, extracting it to a service later is mostly mechanical (see [Strangler Fig Migration](../../09-microservices-patterns/strangler-fig-migration)).
- **Scaling is rarely the reason to split.** A stateless monolith scales horizontally behind a [load balancer](../../03-load-balancing-and-proxies/load-balancers). Teams, release cadence and very different resource profiles are better reasons.

## 3. Scenario: Structuring Modules

Package by **capability**, not by layer. Each module has a public face and a hidden inside.

```
com.shop
├── ShopApplication.java
├── orders/                    ← module
│   ├── OrderService.java      ← public API (root package)
│   ├── OrderPlaced.java       ← public event
│   └── internal/              ← hidden: entities, repositories, controllers
├── inventory/
│   ├── InventoryService.java
│   └── internal/
└── billing/
    ├── BillingService.java
    └── internal/
```

```mermaid
flowchart TB
    subgraph orders
        OA["OrderService (api)"] --> OI["internal: Order, OrderRepository"]
    end
    subgraph inventory
        IA["InventoryService (api)"] --> II["internal: StockItem, StockRepository"]
    end
    subgraph billing
        BA["BillingService (api)"] --> BI["internal: Invoice, InvoiceRepository"]
    end
    OI -->|"allowed: calls api"| IA
    OI -.->|"publishes OrderPlaced"| BA
    OI -.->|"forbidden: internal access"| II
    linkStyle 5 stroke:red
```

Rules worth enforcing:

| Rule | Enforced by |
|---|---|
| No access to another module's `internal` | Spring Modulith `ApplicationModules.verify()`, ArchUnit |
| No cycles between modules | Same tests |
| No joins across module tables | Separate schemas, code review, one DB user per module if strict |
| Cross-module side effects through events | `@ApplicationModuleListener` |

## 4. Scenario: Communication Between Modules

| Style | When | Cost |
|---|---|---|
| **Direct call** to the other module's API | You need an answer now (query, validation) | Compile-time dependency; caller fails if callee fails |
| **Domain event, same transaction** | Side effect must be atomic with the change | Listener failure rolls back the publisher |
| **Domain event, after commit** (asynchronous) | Side effect may be delayed; modules stay independent | Eventual consistency; needs a publication log so events are not lost |

```mermaid
sequenceDiagram
    participant C as Client
    participant O as orders
    participant DB as Database
    participant R as Event publication registry
    participant B as billing
    C->>O: placeOrder()
    O->>DB: INSERT order
    O->>R: record OrderPlaced (same transaction)
    O-->>C: 201 Created
    Note over O,R: commit
    R->>B: deliver OrderPlaced (async, after commit)
    B->>DB: INSERT invoice
    B->>R: mark publication complete
```

The event publication registry is an in-process [transactional outbox](../../06-messaging-and-streaming/transactional-outbox): the event is stored with the business change, and incomplete publications are retried on restart. Externalising the same event to Kafka later is a configuration change, which is what makes extraction cheap.

## 5. Scenario: Extracting a Module to a Service

When a module needs its own release cycle, scaling or technology:

```mermaid
flowchart LR
    S1["1 Module owns its schema<br/>and talks via API + events"] --> S2["2 Externalise its events<br/>to a broker"]
    S2 --> S3["3 Deploy module as a service,<br/>route API calls over HTTP/gRPC"]
    S3 --> S4["4 Move its schema<br/>to a separate database"]
    S4 --> S5["5 Delete the in-process copy"]
```

If step 1 is not true, extraction is not mechanical: first untangle shared tables and internal calls inside the monolith, where the compiler and transactions still help.

## 6. Scenario: Scaling a Monolith

| Pressure | Response that keeps one deployable |
|---|---|
| CPU-bound traffic | More stateless instances behind a load balancer |
| Read-heavy database | Read replicas, [caching](../../04-caching/caching-strategies) |
| Slow background work | Same artifact started in a "worker" profile, consuming a queue |
| One hot feature | Separate deployment of the same artifact with only that route enabled |
| Build and test time | Module-level tests, incremental builds, Gradle/Maven modules |
| Many teams | Clear module ownership (CODEOWNERS), module API review |

Shopify, GitHub and Basecamp run very large modular monoliths. Splitting is a decision, not an inevitability.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Monolith vs microservices | One deploy, local transactions, simple ops; all teams share a release train | Independent deploys and scaling; distributed failures, eventual consistency, platform cost |
| Unstructured vs modular | Fast to start, slows down with size | Upfront boundary design and tests; change stays local |
| Sync calls vs events between modules | Simple, immediate answer, tighter coupling | Decoupled, extraction-ready; eventual consistency inside one app |
| Shared schema vs schema per module | Easy joins and reports | Independent evolution; reports need a read model |
| One Maven/Gradle module vs many | Simple build; boundaries checked by tests | Boundaries checked by the compiler; more build config |

## 8. Anti-patterns

- **Package by layer at scale:** a `service` package with 300 classes from every domain.
- **Shared entities:** one `Customer` JPA entity used by orders, billing and support, each adding fields.
- **Cross-module joins** and repositories that read another module's tables.
- **Microservices first** for a new product with one team and an unclear domain.
- **Distributed monolith:** services that must be released together or share a database.
- **A `common` or `util` module** that every module depends on and that grows business logic.
- **Boundaries only in a diagram:** no test fails when someone imports `internal`.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Module model, boundary verification, docs | Spring Modulith (`ApplicationModules`, `@ApplicationModule`) |
| Reliable events between modules | Spring Modulith event publication registry, `@ApplicationModuleListener` |
| Test one module alone | `@ApplicationModuleTest` |
| Architecture rules | ArchUnit |
| Compile-time boundaries | Maven/Gradle multi-module builds, Java Platform Module System |
| Generated diagrams | Spring Modulith `Documenter` (C4 / PlantUML) |

```java
// orders/OrderService.java: the module's public API
@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orders;               // orders.internal: not visible outside
    private final InventoryService inventory;           // another module's public API
    private final ApplicationEventPublisher events;

    @Transactional
    public OrderId place(PlaceOrder cmd) {
        inventory.reserve(cmd.items());                  // synchronous: need the answer now
        var order = orders.save(Order.from(cmd));
        events.publishEvent(new OrderPlaced(order.id(), order.total())); // stored in the registry
        return order.id();
    }
}

// billing/internal/InvoiceCreator.java
@Component
class InvoiceCreator {
    @ApplicationModuleListener   // async, after commit, in its own transaction, retried if incomplete
    void on(OrderPlaced event) { /* create invoice */ }
}
```

```java
// One test keeps the boundaries honest.
class ModularityTests {
    ApplicationModules modules = ApplicationModules.of(ShopApplication.class);

    @Test void verifiesModuleStructure() { modules.verify(); }        // no cycles, no internal access
    @Test void writesDocs() { new Documenter(modules).writeDocumentation(); }
}
```

## 10. Design Checklist

- [ ] Modules named after business capabilities, not technical layers
- [ ] Each module has a small public API; everything else is `internal`
- [ ] Each module owns its tables; no cross-module joins or writes
- [ ] Module dependency graph has no cycles, verified in a test
- [ ] Side effects across modules go through events with a publication log
- [ ] Each module can be tested alone
- [ ] Stateless instances, so the monolith scales horizontally
- [ ] Criteria written down for when a module would be extracted

---

## 11. Interview Questions

1. **What is a modular monolith?**
   One deployable unit whose code is split into business modules with enforced boundaries, each owning its data and exposing a small API.

2. **Why start with a monolith?**
   Simpler deployment, local transactions, easy debugging and cheap refactoring while the domain is still being learned. Boundaries are cheap to move in one codebase.

3. **What is a distributed monolith?**
   Services that cannot be deployed or changed independently, usually because they share a database or call each other synchronously for every request.

4. **How do you enforce module boundaries in Java?**
   Spring Modulith `verify()` or ArchUnit tests, package-private internals, separate build modules, and a schema per module.

5. **How do modules communicate?**
   Direct calls to a public API when an answer is needed; events, preferably after commit with an outbox, for side effects.

6. **When would you extract a module to a microservice?**
   When it needs an independent release cycle, very different scaling or resources, a different technology, or a separate team that is blocked by the shared release.

7. **Can a monolith scale?**
   Yes: stateless instances behind a load balancer, read replicas, caches and worker profiles. Data and team scaling are the harder limits.

---

## 12. References

- Simon Brown, *Modular Monoliths* (GOTO 2018) and *Software Architecture for Developers*
- Martin Fowler, *MonolithFirst* (2015)
- Spring Modulith reference documentation
- Kamil Grzybek, *Modular Monolith: A Primer* and the `modular-monolith-with-ddd` sample
- Shopify Engineering, *Deconstructing the Monolith* (2019)
- Sam Newman, *Monolith to Microservices* (O'Reilly, 2019)
