# Layered Architecture

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Layered (n-tier) architecture splits code into **horizontal layers**, each with one kind of responsibility. A layer may call only the layer below it. It is the default shape of most Spring Boot applications.

```mermaid
flowchart TB
    P["Presentation<br/>@RestController, DTOs, validation"] --> A["Application / Service<br/>@Service, @Transactional, use-case flow"]
    A --> D["Domain<br/>entities, business rules"]
    D --> I["Persistence / Infrastructure<br/>@Repository, JPA, HTTP clients"]
    I --> DB[("Database")]
```

| Layer | Responsibility | Must not |
|---|---|---|
| **Presentation** | HTTP mapping, request validation, DTO ↔ model, status codes | Contain business rules or open transactions |
| **Application (service)** | Orchestrate a use case, transaction boundary, security checks | Know about HTTP or SQL |
| **Domain** | Business rules and invariants | Depend on frameworks if avoidable |
| **Persistence** | Store and load data, call external systems | Decide business outcomes |

### Closed and open layers

| Kind | Meaning | Example |
|---|---|---|
| **Closed** (default) | A request must pass through the layer; callers cannot skip it | Controllers may not call repositories directly |
| **Open** | Callers may skip it | A shared "utilities" layer any layer may use |

Closed layers give **isolation**: a change in persistence affects only the service layer above it. Each open layer is a deliberate exception and should be written down.

### Strict vs relaxed layering

```mermaid
flowchart LR
    subgraph Strict
        direction TB
        P1[Presentation] --> S1[Service] --> R1[Repository]
    end
    subgraph Relaxed
        direction TB
        P2[Presentation] --> S2[Service] --> R2[Repository]
        P2 -.->|"skips a layer"| R2
    end
```

Relaxed layering saves code for simple reads but slowly turns into "every layer calls every layer".

## 2. Why It Matters for an Architect

- **Everyone knows it.** New developers are productive on day one; frameworks and tutorials assume it.
- **It separates technical concerns**, which suits CRUD-heavy systems where the hard part is data access, not rules.
- **Its weakness is dependency direction.** The domain sits *above* persistence, so business code depends on the database model. [Hexagonal](../hexagonal-architecture) and [Clean](../clean-architecture) architectures invert exactly this arrow.
- **It does not partition by business capability.** A change to "orders" touches every layer, and a large app becomes one big layered monolith. Combine it with [modules](../monolith-and-modular-monolith): layers *inside* each module.
- **Layers are not tiers.** Layers are a code organisation; tiers are separate deployments (browser, app server, DB). Three layers usually run in one tier.

## 3. Scenario: A Request Through the Layers

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctl as OrderController
    participant Svc as OrderService
    participant Dom as Order (entity)
    participant Repo as OrderRepository
    participant DB as PostgreSQL
    C->>Ctl: POST /orders {items}
    Ctl->>Ctl: validate DTO (@Valid)
    Ctl->>Svc: placeOrder(command)
    Note over Svc: @Transactional begins
    Svc->>Dom: Order.create(items)
    Dom-->>Svc: order (rules checked)
    Svc->>Repo: save(order)
    Repo->>DB: INSERT
    Note over Svc: commit
    Svc-->>Ctl: OrderId
    Ctl-->>C: 201 Created, Location header
```

Where each concern lives:

| Concern | Layer |
|---|---|
| `@Valid`, JSON shape, HTTP status, [RFC 9457 errors](../../02-networking-and-apis/rest-api-design) | Presentation |
| `@Transactional`, `@PreAuthorize`, calling several repositories | Application |
| "An order needs at least one item", total calculation | Domain |
| SQL, JPA mapping, retries on the HTTP client | Persistence |

## 4. Scenario: Packaging — by Layer or by Feature

```
Package by layer                    Package by feature (layers inside)
com.shop.controller                 com.shop.orders
  OrderController                     OrderController
  CustomerController                  OrderService
com.shop.service                      Order
  OrderService                        OrderRepository
  CustomerService                   com.shop.customers
com.shop.repository                   CustomerController
  OrderRepository                     CustomerService
  CustomerRepository                  ...
```

| | By layer | By feature |
|---|---|---|
| Find all code for "orders" | Search four packages | One package |
| Visibility | Everything `public` | Repositories and entities can be package-private |
| Growth | Packages with hundreds of classes | Packages stay small |
| Extraction to a module/service | Hard | Natural |

Prefer **package by feature, layered inside**. It keeps the familiar layers and adds business boundaries.

## 5. Scenario: The Anemic Domain Problem

In many layered apps the "domain" layer is just JPA entities with getters and setters, and all rules sit in services.

```mermaid
flowchart LR
    subgraph Anemic["Anemic: rules in services"]
        S1["OrderService<br/>checks status and items itself<br/>order.setStatus(PAID)"] --> E1["Order<br/>getters / setters"]
    end
    subgraph Rich["Rich: rules in the entity"]
        S2["OrderService<br/>order.pay(payment)"] --> E2["Order.pay()<br/>checks state, sets status,<br/>records event"]
    end
```

| | Anemic | Rich |
|---|---|---|
| Fits | CRUD, thin rules | Real invariants and state transitions |
| Risk | Same rule duplicated in several services; any code can put the entity in an invalid state | Entity tied to JPA annotations unless mapped separately |

For CRUD screens the anemic form is fine. Once rules matter, move them into the entity or into a [DDD](../domain-driven-design) aggregate.

## 6. Scenario: Where Cross-cutting Concerns Go

| Concern | Mechanism | Layer |
|---|---|---|
| Transactions | `@Transactional` | Application |
| Authorization | `@PreAuthorize`, method security | Application |
| Authentication | Spring Security filter chain | Before presentation |
| Error mapping | `@RestControllerAdvice` + `ProblemDetail` | Presentation |
| Logging, tracing, metrics | Filters, AOP, Micrometer Observation | All, via aspects |
| Caching | `@Cacheable` | Application or persistence |

Keep transactions in the service layer: a transaction opened in the controller (or by `spring.jpa.open-in-view=true`) holds a DB connection for the whole request, including JSON rendering.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Layered vs hexagonal/clean | Familiar, little ceremony; domain depends on persistence | Domain independent of frameworks; more interfaces and mapping |
| Closed vs open layers | Isolation, some pass-through code | Less code, changes ripple further |
| Entity as API model vs DTOs | Less code; DB schema leaks into the API | Stable API contract; mapping code |
| JPA entity as domain model vs separate | One class; JPA rules (no-arg constructors, proxies) shape the domain | Clean domain; mapping between two models |
| By layer vs by feature | Matches tutorials | Business boundaries, smaller visibility |

## 8. Anti-patterns

- **Sinkhole:** most requests pass through every layer with no logic added. A few are fine; if most are, the layers are ceremony.
- **Controllers calling repositories** "just this once", until the service layer is bypassed everywhere.
- **Entities returned from controllers:** lazy-loading exceptions, leaking internal fields, schema changes breaking clients.
- **Open Session in View** left on: hidden queries during serialization, long-held connections.
- **Business rules in controllers** or in SQL triggers no one can find.
- **God service:** `OrderService` with 3,000 lines handling every use case. Split by use case.
- **Circular dependencies between services** in the same layer.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Layer stereotypes | `@RestController`, `@Service`, `@Repository` |
| DTO mapping | Java records, MapStruct |
| Validation | Jakarta Bean Validation (`@Valid`, `@NotNull`) |
| Error responses | `@RestControllerAdvice`, `ProblemDetail` |
| Layer rules | ArchUnit `layeredArchitecture()` |
| Test one layer | `@WebMvcTest`, `@DataJpaTest`, plain unit tests for services |

```java
@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
class OrderController {
    private final OrderService service;

    @PostMapping
    ResponseEntity<OrderResponse> place(@Valid @RequestBody PlaceOrderRequest req) {
        OrderId id = service.placeOrder(req.toCommand());
        return ResponseEntity.created(URI.create("/orders/" + id.value()))
                             .body(new OrderResponse(id.value()));
    }
}

@Service
@RequiredArgsConstructor
class OrderService {
    private final OrderRepository orders;

    @Transactional
    public OrderId placeOrder(PlaceOrderCommand cmd) {
        Order order = Order.create(cmd.customerId(), cmd.items());   // rule lives in the entity
        return orders.save(order).id();
    }
}
```

```java
// ArchUnit: fail the build when a layer is skipped.
@AnalyzeClasses(packages = "com.shop")
class LayerRules {
    @ArchTest
    static final ArchRule layers = layeredArchitecture().consideringAllDependencies()
            .layer("Web").definedBy("..web..")
            .layer("Service").definedBy("..service..")
            .layer("Persistence").definedBy("..persistence..")
            .whereLayer("Web").mayNotBeAccessedByAnyLayer()
            .whereLayer("Service").mayOnlyBeAccessedByLayers("Web")
            .whereLayer("Persistence").mayOnlyBeAccessedByLayers("Service");
}
```

## 10. Design Checklist

- [ ] Each layer's responsibility written down; open layers named explicitly
- [ ] Controllers never call repositories
- [ ] DTOs at the API boundary; entities never serialized directly
- [ ] Transactions start in the service layer; `open-in-view` disabled
- [ ] Business rules in the domain, not in controllers or SQL
- [ ] Packaged by feature, layers inside each feature
- [ ] Layer rules checked by ArchUnit
- [ ] Decided consciously whether hexagonal/clean is needed instead

---

## 11. Interview Questions

1. **What is layered architecture?**
   Code split into horizontal layers (presentation, service, domain, persistence), each calling only the one below.

2. **Closed vs open layer?**
   A closed layer must be passed through; an open layer may be skipped. Closed layers isolate change.

3. **What is the architecture sinkhole anti-pattern?**
   Requests that pass through every layer without any logic being added. Tolerable for a small share of requests; a sign of needless layering if it is most of them.

4. **Main weakness of layered architecture?**
   The domain depends on persistence, so business code is coupled to the database and frameworks, and it does not partition by business capability.

5. **Layer vs tier?**
   A layer is a logical code grouping; a tier is a physical deployment unit.

6. **Where does `@Transactional` belong?**
   On the application/service layer, around one use case.

7. **Why not return JPA entities from controllers?**
   It couples the API to the schema, leaks fields, and triggers lazy-loading problems during serialization.

---

## 12. References

- Mark Richards, Neal Ford, *Fundamentals of Software Architecture*, ch. 10 (Layered Architecture Style)
- Martin Fowler, *Patterns of Enterprise Application Architecture* (Service Layer, Domain Model, Transaction Script)
- Martin Fowler, *AnemicDomainModel* (2003)
- Simon Brown, *Package by component and architecturally-aligned testing*
- ArchUnit user guide, *Layer Checks*
