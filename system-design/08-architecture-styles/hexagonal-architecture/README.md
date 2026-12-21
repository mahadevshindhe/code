# Hexagonal Architecture

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Hexagonal architecture (Alistair Cockburn, 2005), also called **Ports and Adapters**, puts the application core in the middle and everything technical (web, database, broker, other services) outside it. The core talks to the outside only through **ports**, interfaces it owns. **Adapters** implement or call those ports for one specific technology.

```mermaid
flowchart LR
    subgraph Driving["Driving side (primary)"]
        REST["REST controller"]
        CLI["CLI / scheduler"]
        KC["Kafka consumer"]
        T["Test"]
    end
    subgraph Core["Application core"]
        IP(["Inbound port<br/>PlaceOrderUseCase"])
        S["Use case + domain<br/>OrderService, Order"]
        OP1(["Outbound port<br/>LoadOrderPort / SaveOrderPort"])
        OP2(["Outbound port<br/>PaymentPort"])
        OP3(["Outbound port<br/>EventPublisherPort"])
        IP --> S
        S --> OP1
        S --> OP2
        S --> OP3
    end
    subgraph Driven["Driven side (secondary)"]
        JPA["JPA adapter"]
        PAY["Stripe HTTP adapter"]
        KP["Kafka producer adapter"]
    end
    REST --> IP
    CLI --> IP
    KC --> IP
    T --> IP
    JPA -.->|implements| OP1
    PAY -.->|implements| OP2
    KP -.->|implements| OP3
```

**The one rule:** source-code dependencies point **inward**. The core imports nothing from Spring MVC, JPA, Kafka or Stripe. Adapters import the core.

### Vocabulary

| Term | Meaning | Example |
|---|---|---|
| **Inbound (driving) port** | Interface the outside world uses to drive the app; implemented by the core | `PlaceOrderUseCase` |
| **Outbound (driven) port** | Interface the core needs from the outside; declared by the core, implemented by an adapter | `SaveOrderPort`, `PaymentPort` |
| **Driving (primary) adapter** | Turns an external trigger into a call on an inbound port | REST controller, Kafka listener, scheduled job |
| **Driven (secondary) adapter** | Implements an outbound port with a technology | JPA repository, REST client, Kafka producer |

The hexagon shape has no meaning; it only gives room to draw several ports. "Inside vs outside" is what matters.

### Dependency inversion is the trick

```mermaid
flowchart LR
    subgraph Layered["Layered: core depends on DB"]
        direction LR
        LS[OrderService] --> LR[OrderJpaRepository]
    end
    subgraph Hex["Hexagonal: DB depends on core"]
        direction LR
        HS[OrderService] --> HP(["SaveOrderPort (core)"])
        HA[OrderJpaAdapter] -.->|implements| HP
    end
```

The interface lives in the core, so the arrow from the database adapter points *into* the core.

## 2. Why It Matters for an Architect

- **Business logic becomes testable without infrastructure.** Use cases run in plain unit tests with in-memory adapters, in milliseconds.
- **Technology can change at the edge.** Swapping REST for gRPC, Postgres for Mongo, or Stripe for Adyen means a new adapter, not a rewrite of the rules.
- **The same use case gets many entry points.** HTTP, a Kafka message and a nightly batch all call one `PlaceOrderUseCase`, so behaviour cannot drift.
- **It makes boundaries visible.** Every external dependency is a named port, which is a ready-made list for failure handling, [resilience](../../09-microservices-patterns/circuit-breaker-resilience4j) and contract tests.
- **It costs code.** Ports, adapters and mapping between domain and persistence models add files. Worth it when the domain has real rules; overkill for CRUD.

## 3. Scenario: Placing an Order

```mermaid
sequenceDiagram
    participant HTTP as OrderController (driving adapter)
    participant UC as PlaceOrderService (core)
    participant Dom as Order (domain)
    participant Pay as PaymentPort
    participant PA as StripeAdapter (driven)
    participant Save as SaveOrderPort
    participant JA as OrderJpaAdapter (driven)
    HTTP->>UC: placeOrder(PlaceOrderCommand)
    UC->>Dom: Order.place(customer, items)
    UC->>Pay: authorize(orderId, total)
    Pay->>PA: (implementation)
    PA-->>UC: PaymentResult
    UC->>Dom: order.markPaid(result)
    UC->>Save: save(order)
    Save->>JA: (implementation)
    JA-->>UC: ok
    UC-->>HTTP: OrderId
```

The core sees only `PaymentPort` and `SaveOrderPort`. Stripe's SDK types and JPA annotations never cross the boundary.

## 4. Scenario: Package Layout

```
com.shop.orders
├── domain/                         ← pure Java: Order, OrderLine, Money, OrderPlaced
├── application/
│   ├── port/in/PlaceOrderUseCase.java
│   ├── port/out/SaveOrderPort.java
│   ├── port/out/PaymentPort.java
│   └── PlaceOrderService.java      ← implements PlaceOrderUseCase
└── adapter/
    ├── in/web/OrderController.java
    ├── in/messaging/CheckoutListener.java
    ├── out/persistence/OrderJpaEntity.java, OrderJpaAdapter.java
    └── out/payment/StripePaymentAdapter.java
```

| Package | May depend on |
|---|---|
| `domain` | Nothing but the JDK (and maybe small libraries) |
| `application` | `domain` |
| `adapter` | `application`, `domain`, frameworks |
| Spring configuration | Everything; wires adapters to ports |

## 5. Scenario: Testing Pyramid by Ring

```mermaid
flowchart TB
    E2E["Few: end-to-end<br/>whole app + Testcontainers"]
    AD["Some: adapter tests<br/>@DataJpaTest, @WebMvcTest, WireMock"]
    UC["Many: use case tests<br/>plain JUnit, fake ports"]
    E2E --> AD --> UC
```

| Ring | Test | Speed |
|---|---|---|
| Domain + use cases | JUnit with in-memory port implementations | ms |
| Driven adapters | Against real tech: Postgres in Testcontainers, WireMock for HTTP | s |
| Driving adapters | `@WebMvcTest` with the use case mocked | s |
| Whole app | A few happy and failure paths | tens of s |

A fake port is often 10 lines (`Map<OrderId, Order>`), which is the main day-to-day payoff.

## 6. Scenario: Mapping Strategies

The domain model and the persistence model can be the same class or different.

| Strategy | How | Good | Bad |
|---|---|---|---|
| **No mapping** | Domain class carries JPA annotations | Least code | JPA rules leak into the domain (no-arg constructor, mutable fields, lazy proxies) |
| **Two-way mapping** | `Order` ↔ `OrderJpaEntity` in the adapter | Clean domain; schema can differ | Mapping code, more classes |
| **Full mapping** | Separate models per port, incl. command objects for inbound | Every boundary explicit | Most code; worth it only at strong boundaries |

Pragmatic default: commands/DTOs on the inbound side, two-way mapping on persistence only when the domain has real invariants.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Hexagonal vs layered | Framework-free core, easy testing, swappable tech | Fewer classes, familiar; domain coupled to persistence |
| One port per use case vs one per aggregate | Fine-grained, small interfaces, more files | Fewer files, interfaces grow |
| Separate persistence model | Clean domain | Mapping code and bugs |
| Strict (separate Gradle modules) vs package rules | Compiler enforces direction | Easier build; needs ArchUnit to enforce |
| Ports for everything vs only volatile dependencies | Uniform | Pragmatic: no port for the logger or clock unless you need to fake it |

## 8. Anti-patterns

- **Ports that leak technology:** `SaveOrderPort.save(OrderJpaEntity)` or a port returning `ResponseEntity`.
- **Business logic in adapters:** a controller that decides discounts, a JPA adapter that validates state transitions.
- **Interface for every class** in the core, including ones that will never have a second implementation and need no faking.
- **Domain importing Spring** (`@Service`, `@Transactional`) "for convenience", silently reversing the arrow.
- **Hexagonal for a CRUD screen:** five classes to update one column.
- **Adapters calling each other** instead of going through the core.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Wiring adapters to ports | Spring `@Configuration` / component scan on adapters only |
| Mapping | MapStruct, hand-written mappers |
| Enforcing direction | ArchUnit `onionArchitecture()`, separate Gradle/Maven modules, jMolecules `@Port`/`@Adapter` + ArchUnit rules |
| Testing driven adapters | Testcontainers, WireMock, Spring Cloud Contract |
| Example code base | Tom Hombergs, *buckpal* |

```java
// application/port/in
public interface PlaceOrderUseCase {
    OrderId placeOrder(PlaceOrderCommand command);
}

// application/port/out
public interface PaymentPort {
    PaymentResult authorize(OrderId orderId, Money amount);
}
public interface SaveOrderPort {
    void save(Order order);
}

// application: no Spring MVC, no JPA, no Stripe
public class PlaceOrderService implements PlaceOrderUseCase {
    private final PaymentPort payments;
    private final SaveOrderPort orders;

    public PlaceOrderService(PaymentPort payments, SaveOrderPort orders) {
        this.payments = payments;
        this.orders = orders;
    }

    @Override
    public OrderId placeOrder(PlaceOrderCommand cmd) {
        Order order = Order.place(cmd.customerId(), cmd.lines());
        order.markPaid(payments.authorize(order.id(), order.total()));
        orders.save(order);
        return order.id();
    }
}

// adapter/out/persistence
@Component
@RequiredArgsConstructor
class OrderJpaAdapter implements SaveOrderPort {
    private final SpringDataOrderRepository repo;
    private final OrderMapper mapper;

    @Override
    public void save(Order order) { repo.save(mapper.toEntity(order)); }
}

// configuration: the only place that knows both sides
@Configuration
class OrderConfig {
    @Bean
    PlaceOrderUseCase placeOrderUseCase(PaymentPort p, SaveOrderPort s) {
        return new TransactionalPlaceOrder(new PlaceOrderService(p, s)); // transaction added at the edge
    }
}
```

```java
// Use case test: no Spring, no DB.
@Test
void placesAndPaysOrder() {
    var saved = new HashMap<OrderId, Order>();
    PaymentPort approve = (id, amount) -> PaymentResult.approved("ref-1");
    var service = new PlaceOrderService(approve, o -> saved.put(o.id(), o));

    OrderId id = service.placeOrder(new PlaceOrderCommand(CUSTOMER, LINES));

    assertThat(saved.get(id).status()).isEqualTo(OrderStatus.PAID);
}
```

`TransactionalPlaceOrder` is a small decorator that adds `@Transactional`; many teams simply annotate the service instead and accept one Spring import in the application ring.

## 10. Design Checklist

- [ ] Domain and application packages import no framework or driver types
- [ ] Every external system reached through an outbound port named in business terms
- [ ] Each use case exposed through an inbound port; all entry points call it
- [ ] Adapters contain translation only, no business decisions
- [ ] Use case tests run without Spring or a database
- [ ] Driven adapters tested against real technology (Testcontainers, WireMock)
- [ ] Dependency direction enforced by ArchUnit or build modules
- [ ] Mapping strategy chosen per boundary, not by habit

---

## 11. Interview Questions

1. **What is hexagonal architecture?**
   The application core is isolated from technology; it communicates through ports (interfaces it owns) implemented or driven by adapters.

2. **Driving vs driven adapters?**
   Driving adapters call into the app (REST, consumers, schedulers). Driven adapters are called by the app through outbound ports (DB, HTTP clients, producers).

3. **How does it differ from layered architecture?**
   The persistence dependency is inverted: the core defines the interface and the DB adapter implements it, so the core depends on nothing technical.

4. **What is the main benefit?**
   Business logic testable in isolation and technology replaceable at the edges.

5. **What is the main cost?**
   More interfaces and mapping; overkill for simple CRUD.

6. **Should JPA entities be domain objects?**
   For simple models, often acceptable. When invariants matter, keep a pure domain model and map in the persistence adapter.

7. **Hexagonal vs Clean vs Onion?**
   Same core idea, dependencies point inward. Clean and Onion name more inner rings (entities, use cases); hexagonal focuses on ports and adapters at the edge.

---

## 12. References

- Alistair Cockburn, *Hexagonal Architecture* (alistair.cockburn.us, 2005)
- Tom Hombergs, *Get Your Hands Dirty on Clean Architecture* (2nd ed., 2023) and the *buckpal* repository
- Jeffrey Palermo, *The Onion Architecture* (2008)
- Steve Freeman, Nat Pryce, *Growing Object-Oriented Software, Guided by Tests*
- jMolecules documentation, *Architecture annotations*
