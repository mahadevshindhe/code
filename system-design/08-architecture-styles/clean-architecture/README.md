# Clean Architecture

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Clean Architecture (Robert C. Martin, 2012) arranges code in **concentric rings**. Inner rings hold the most stable, most valuable policy; outer rings hold details that change often. The **Dependency Rule**: source-code dependencies only point inward. Nothing in an inner ring knows the name of anything in an outer ring.

```mermaid
flowchart TB
    subgraph R4["Frameworks & Drivers: Spring, JPA, Kafka, web UI, DB"]
        subgraph R3["Interface Adapters: controllers, presenters, gateways, mappers"]
            subgraph R2["Application Business Rules: use cases / interactors"]
                R1["Enterprise Business Rules:<br/>entities, value objects"]
            end
        end
    end
```

| Ring | Contains | Changes when |
|---|---|---|
| **Entities** | Business objects and rules valid across all applications of the enterprise | The business itself changes |
| **Use cases** | Application-specific flows: "place order", "cancel subscription" | A feature changes |
| **Interface adapters** | Convert data between use-case format and external format (controllers, presenters, repository implementations) | API or storage format changes |
| **Frameworks & drivers** | Spring Boot, database, broker, web framework | A library is upgraded or replaced |

Clean Architecture is a synthesis of [Hexagonal](../hexagonal-architecture), Onion, DCI and BCE. All share the inward dependency rule; Clean adds explicit names for the inner rings and for the data crossing boundaries.

## 2. Why It Matters for an Architect

- **The framework is a detail.** Spring, JPA and Kafka sit at the outer ring, so they can be upgraded (Boot 3 → 4) or replaced without touching business rules.
- **Use cases are first-class.** The `usecase` package reads like a list of what the system does ("screaming architecture"), instead of a list of controllers.
- **Testability is built in.** Entities and use cases are plain Java, tested without containers.
- **It forces decisions to be deferred.** You can build and test the use cases before choosing a database.
- **It is easy to overdo.** Strict input/output boundaries, presenters and request/response models per use case can triple the class count. Apply rigour where the domain is complex, keep thin services thin.

## 3. Scenario: Control Flow vs Dependency Direction

The flow of control goes outward and back (controller → use case → database → presenter), but dependencies all point inward. Interfaces owned by the inner ring make this possible.

```mermaid
flowchart LR
    C["Controller<br/>(adapter)"] -->|calls| IB(["Input boundary<br/>interface (use case ring)"])
    I["Interactor<br/>(use case)"] -.->|implements| IB
    I -->|calls| G(["Gateway interface<br/>(use case ring)"])
    R["JPA gateway<br/>(adapter)"] -.->|implements| G
    I -->|calls| OB(["Output boundary<br/>interface (use case ring)"])
    P["Presenter<br/>(adapter)"] -.->|implements| OB
    P --> VM["View model / response"]
```

```mermaid
sequenceDiagram
    participant Ctl as Controller
    participant In as PlaceOrderInteractor
    participant Ent as Order (entity)
    participant Gw as OrderGateway (impl)
    participant Pr as Presenter (impl)
    Ctl->>In: execute(PlaceOrderRequest)
    In->>Ent: Order.place(...)
    Ent-->>In: order
    In->>Gw: save(order)
    In->>Pr: present(PlaceOrderResponse)
    Pr-->>Ctl: view model / HTTP response
```

## 4. Scenario: Data Crossing Boundaries

Only simple data structures cross a ring boundary, in the form most convenient for the **inner** ring.

| Boundary | Data | Example |
|---|---|---|
| Web → use case | Request model (plain record) | `PlaceOrderRequest(customerId, lines)` |
| Use case → web | Response model | `PlaceOrderResponse(orderId, total)` |
| Use case ↔ gateway | Entities or simple records | `Order` |
| Never across | Framework objects | `HttpServletRequest`, `ResultSet`, JPA entities, Kafka `ConsumerRecord` |

Passing a JPA entity or `ResponseEntity` into a use case breaks the rule just as an `import` would.

## 5. Scenario: Screaming Architecture — Package Layout

```
com.shop
├── entity/                   Order, OrderLine, Money, Customer       (pure Java)
├── usecase/
│   ├── placeorder/           PlaceOrderInputBoundary, PlaceOrderInteractor,
│   │                         PlaceOrderRequest, PlaceOrderResponse, PlaceOrderOutputBoundary
│   ├── cancelorder/
│   └── gateway/              OrderGateway, PaymentGateway            (interfaces)
├── adapter/
│   ├── web/                  OrderController, PlaceOrderPresenter
│   ├── persistence/          OrderJpaEntity, JpaOrderGateway
│   └── payment/              StripePaymentGateway
└── config/                   Spring wiring (the "main" component)
```

The **Main component** (here `config` plus the `@SpringBootApplication` class) is the dirtiest part: it knows every concrete class and plugs adapters into boundaries. Everything else stays clean because Main absorbs the knowledge.

## 6. Scenario: How Strict to Be

| Element | Strict Clean | Pragmatic Spring |
|---|---|---|
| Input boundary interface | Yes, per use case | Often skipped; controller calls the interactor class |
| Output boundary + presenter | Yes | Use case returns a response record; controller maps it |
| Request/response model per use case | Yes | Yes (cheap with records) |
| Separate persistence model | Yes | Only when the domain has invariants JPA would distort |
| `@Transactional` on interactor | No (framework in inner ring) | Commonly accepted |
| Build-enforced rings | Separate Gradle modules | Package rules + ArchUnit |

```mermaid
flowchart LR
    CRUD["CRUD / reporting"] -->|"layered or<br/>thin services"| L1[Low ceremony]
    MID["Some rules,<br/>several entry points"] -->|"hexagonal / pragmatic clean"| L2[Medium]
    CORE["Core domain,<br/>long life, many integrations"] -->|"strict clean + DDD"| L3[High]
```

Choose per module: a [modular monolith](../monolith-and-modular-monolith) can use strict Clean for pricing and a plain layered style for admin screens.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Clean vs layered | Framework-independent core, testable, long-lived | Less code, faster for simple features |
| Presenter vs return value | Use case controls output format, fully decoupled | Simpler, natural in REST controllers |
| Strict rings vs pragmatic | No framework leaks, more boilerplate | Fewer classes, small leaks (`@Transactional`) |
| One interactor per use case vs service class | Small, focused classes, many files | Fewer files, services grow large |
| Separate Gradle modules per ring | Compiler enforces the rule | Slower builds, more config |

## 8. Anti-patterns

- **Ceremony everywhere:** six classes per endpoint for a CRUD admin screen.
- **Entities depending on use cases** or on DTOs.
- **Use cases that only forward** to a repository, with all logic in controllers.
- **Framework creep** into inner rings: Jackson annotations on entities, `Pageable` in use-case signatures.
- **Shared "common DTO" package** used by all rings, which couples everything to everything.
- **Mistaking folders for architecture:** correct package names but imports that point outward.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Ring enforcement | ArchUnit `onionArchitecture()`, Gradle/Maven modules, JPMS |
| Request/response models | Java records |
| Mapping | MapStruct |
| Wiring | Spring `@Configuration` in a `config` / Main package |
| Annotations that document intent | jMolecules (`@ValueObject`, `@Entity`, `@Repository` stereotypes, kept in the domain without Spring) |

```java
// usecase/placeorder
public record PlaceOrderRequest(UUID customerId, List<LineRequest> lines) {}
public record PlaceOrderResponse(UUID orderId, BigDecimal total) {}

public interface PlaceOrderInputBoundary {
    PlaceOrderResponse execute(PlaceOrderRequest request);
}

public final class PlaceOrderInteractor implements PlaceOrderInputBoundary {
    private final OrderGateway orders;       // usecase/gateway: interface
    private final PaymentGateway payments;

    public PlaceOrderInteractor(OrderGateway orders, PaymentGateway payments) {
        this.orders = orders;
        this.payments = payments;
    }

    @Override
    public PlaceOrderResponse execute(PlaceOrderRequest req) {
        Order order = Order.place(new CustomerId(req.customerId()), toLines(req.lines()));
        payments.authorize(order.id(), order.total());
        orders.save(order);
        return new PlaceOrderResponse(order.id().value(), order.total().amount());
    }
}
```

```java
// ArchUnit: the dependency rule as a test
@ArchTest
static final ArchRule clean = onionArchitecture()
        .domainModels("..entity..")
        .applicationServices("..usecase..")
        .adapter("web", "..adapter.web..")
        .adapter("persistence", "..adapter.persistence..")
        .adapter("payment", "..adapter.payment..");
```

## 10. Design Checklist

- [ ] Entities and use cases compile without Spring, JPA or HTTP libraries
- [ ] Each use case is a named class with its own request/response model
- [ ] Gateways (outbound interfaces) declared in the use-case ring
- [ ] No framework objects cross a ring boundary
- [ ] Only the Main/config component knows concrete adapters
- [ ] Rule enforced by ArchUnit or build modules
- [ ] Level of strictness chosen per module and written down (ADR)

---

## 11. Interview Questions

1. **What is the Dependency Rule?**
   Source-code dependencies point only inward; inner rings never name anything in outer rings.

2. **Name the four rings.**
   Entities, use cases, interface adapters, frameworks and drivers.

3. **How can a use case call the database if it cannot depend on it?**
   The use case ring declares a gateway interface; an adapter in an outer ring implements it (dependency inversion).

4. **Clean vs Hexagonal?**
   Same principle. Clean names the inner rings (entities vs use cases) and specifies boundary data and presenters; hexagonal emphasises ports and adapters.

5. **What is "screaming architecture"?**
   A top-level structure that announces what the system does (use cases, domain) rather than which framework it uses.

6. **What is the Main component?**
   The outermost piece that creates concrete objects and wires them together; the only place that knows all implementations.

7. **When is Clean Architecture overkill?**
   Simple CRUD, short-lived apps, or thin integration services where there is little business logic to protect.

---

## 12. References

- Robert C. Martin, *The Clean Architecture* (blog.cleancoder.com, 2012)
- Robert C. Martin, *Clean Architecture: A Craftsman's Guide to Software Structure and Design* (2017)
- Robert C. Martin, *Screaming Architecture* (2011)
- Tom Hombergs, *Get Your Hands Dirty on Clean Architecture* (2nd ed., 2023)
- ArchUnit user guide, *Onion Architecture*
