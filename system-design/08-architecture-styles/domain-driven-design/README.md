# Domain-Driven Design

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Domain-Driven Design (Eric Evans, 2003) is an approach to complex software where **the code models the business domain** and is built in close collaboration with domain experts. It has two halves:

| Half | Question | Tools |
|---|---|---|
| **Strategic design** | How do we split a large domain into parts, and how do those parts relate? | Subdomains, bounded contexts, ubiquitous language, context maps |
| **Tactical design** | How do we model one part in code? | Entities, value objects, aggregates, domain events, repositories, domain services |

```mermaid
flowchart TB
    DOM["Domain: e-commerce"] --> CORE["Core subdomain<br/>Pricing & promotions"]
    DOM --> SUP["Supporting subdomain<br/>Order fulfilment"]
    DOM --> GEN["Generic subdomain<br/>Identity, payments, email"]
    CORE --> BC1["Bounded context: Pricing"]
    SUP --> BC2["Bounded context: Fulfilment"]
    SUP --> BC3["Bounded context: Ordering"]
    GEN --> BC4["Buy / use SaaS:<br/>Keycloak, Stripe, SES"]
```

### Subdomain types

| Type | Meaning | Investment |
|---|---|---|
| **Core** | What makes the business win; competitors can't just buy it | Best people, rich models, DDD tactics |
| **Supporting** | Needed and specific, but not a differentiator | Simpler models, CRUD is fine |
| **Generic** | Solved problem everyone has | Buy or use open source |

## 2. Why It Matters for an Architect

- **Bounded contexts are the best tool for finding module and service boundaries.** A [microservice](../microservices) or a [modular monolith](../monolith-and-modular-monolith) module should sit inside one context, never span two.
- **It tells you where to invest.** Clean/hexagonal architecture and rich models for the core; CRUD and off-the-shelf for the rest.
- **Ubiquitous language reduces translation errors.** When code, tests and conversations use the same words, misunderstandings surface early.
- **Aggregates define transactional consistency boundaries,** which directly decides where you need a local transaction vs a [saga](../../07-distributed-systems/saga-pattern) or eventual consistency.
- **Context maps make team relationships explicit:** who depends on whom, who adapts to whom, where translation layers are needed.

## 3. Scenario: Bounded Contexts and Ubiquitous Language

The same word means different things in different parts of the business. A bounded context is the boundary inside which a model and its language are consistent.

```mermaid
flowchart LR
    subgraph Catalog["Catalog context"]
        P1["Product<br/>name, description,<br/>images, categories"]
    end
    subgraph Pricing["Pricing context"]
        P2["Product<br/>list price, discounts,<br/>tax class"]
    end
    subgraph Shipping["Shipping context"]
        P3["Parcel item<br/>weight, dimensions,<br/>hazard class"]
    end
    Catalog -.->|"ProductId only"| Pricing
    Catalog -.->|"ProductId only"| Shipping
```

One giant `Product` class with 80 fields used everywhere is the opposite of DDD. Each context keeps only what it needs and shares **identifiers**, not models.

How to find contexts:

| Technique | Output |
|---|---|
| **Event Storming** | Sticky-note timeline of domain events; clusters and pivotal events suggest contexts |
| **Domain Storytelling** | Pictographic stories of how actors work |
| **Language boundaries** | Where a word changes meaning or a new expert takes over |
| **Business capabilities** | What the org does, independent of current systems |

## 4. Scenario: Context Mapping

How bounded contexts (and their teams) relate:

```mermaid
flowchart LR
    ORD["Ordering"] -->|"Customer / Supplier"| INV["Inventory"]
    ORD -->|"Conformist"| PAY["Payment provider<br/>(Stripe)"]
    ORD -->|"ACL"| LEG["Legacy ERP"]
    CAT["Catalog"] -->|"Open Host Service +<br/>Published Language"| ORD
    CAT -->|"OHS / PL"| SEARCH["Search"]
    BILL["Billing"] <-->|"Partnership"| ORD
```

| Relationship | Meaning |
|---|---|
| **Partnership** | Two teams succeed or fail together; coordinate releases |
| **Shared Kernel** | A small shared model both teams own; changes need agreement |
| **Customer / Supplier** | Upstream supplier plans around downstream customer needs |
| **Conformist** | Downstream adopts upstream's model as is (common with external APIs) |
| **Anticorruption Layer (ACL)** | Downstream translates upstream's model to protect its own |
| **Open Host Service (OHS)** | Upstream offers a well-defined protocol for many consumers |
| **Published Language (PL)** | Documented shared format (e.g. JSON schema, Avro events) |
| **Separate Ways** | No integration; duplicate instead |

The **ACL** matters most in practice: when integrating a legacy or third-party system, put a translator between its model and yours so its concepts never leak in.

## 5. Scenario: Tactical Building Blocks

```mermaid
classDiagram
    class Order {
        <<Aggregate Root>>
        OrderId id
        CustomerId customerId
        OrderStatus status
        List~OrderLine~ lines
        place()
        addLine(productId, qty, price)
        submit()
        cancel(reason)
    }
    class OrderLine {
        <<Entity>>
        LineId id
        ProductId productId
        Quantity qty
        Money price
    }
    class Money {
        <<Value Object>>
        BigDecimal amount
        Currency currency
        add(Money)
    }
    class OrderSubmitted {
        <<Domain Event>>
        OrderId orderId
        Money total
        Instant occurredAt
    }
    Order "1" *-- "many" OrderLine
    OrderLine --> Money
    Order ..> OrderSubmitted : raises
```

| Building block | Definition | Example |
|---|---|---|
| **Entity** | Has identity that persists through changes | `Order`, `Customer` |
| **Value object** | Defined by its values, immutable, no identity | `Money`, `Address`, `EmailAddress`, `DateRange` |
| **Aggregate** | Cluster of entities/values treated as one unit for changes, with one **root** | `Order` with its `OrderLine`s |
| **Domain event** | Something that happened that domain experts care about | `OrderSubmitted` |
| **Repository** | Collection-like access to aggregates (load and save whole aggregates) | `OrderRepository` |
| **Domain service** | Domain logic that doesn't belong to one entity | `PricingService.priceFor(cart, customer)` |
| **Factory** | Encapsulates complex creation | `Order.place(...)` |
| **Application service** | Orchestrates a use case; thin; no business rules | `PlaceOrderService` |

## 6. Scenario: Designing Aggregates

Vaughn Vernon's rules:

| Rule | Why |
|---|---|
| **Protect true invariants inside one aggregate** | The aggregate is the consistency boundary: one transaction = one aggregate |
| **Design small aggregates** | Large aggregates cause lock contention and load too much data |
| **Reference other aggregates by id** | `customerId`, not `Customer customer`; avoids loading graphs and cross-aggregate transactions |
| **Use eventual consistency between aggregates** | Domain events update other aggregates in later transactions |

```mermaid
sequenceDiagram
    participant AS as Application service
    participant O as Order aggregate
    participant R as OrderRepository
    participant EV as Event bus / outbox
    participant L as Loyalty context
    AS->>R: load(orderId)
    AS->>O: submit()
    O-->>AS: OrderSubmitted
    AS->>R: save(order) + store event (one transaction)
    EV-)L: OrderSubmitted (later)
    L->>L: award points (own transaction)
```

Typical mistakes and fixes:

| Smell | Fix |
|---|---|
| `Customer` aggregate containing all their `Order`s | Separate aggregates; `Order` holds `CustomerId` |
| Two aggregates changed in one transaction | Domain event + eventual consistency, or the invariant shows they are one aggregate |
| Invariant checked in a service across many aggregates | Reconsider boundary, or accept eventual check with compensation |
| Setters on the root | Intention-revealing methods: `cancel(reason)`, not `setStatus(CANCELLED)` |

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Full DDD vs simple CRUD | Models complex rules well; costly to learn and maintain | Fast and simple; collapses under complex rules |
| Rich domain model vs transaction script | Rules live with data, reusable | Procedural, easy for simple flows |
| Small vs large aggregates | Less contention, more eventual consistency | Stronger consistency, contention and big loads |
| Shared kernel vs separate models | Less duplication, coupled teams | Independent teams, translation code |
| ACL vs conformist | Protects your model, extra layer | Less code, foreign concepts leak in |
| JPA entities as aggregates | One model, less mapping | JPA constraints shape the domain |

## 8. Anti-patterns

- **DDD everywhere,** including generic and CRUD subdomains.
- **Anemic domain model** in the core domain: entities with only getters/setters.
- **One enterprise-wide canonical model** ("the Customer") shared by every system.
- **Big aggregates** that load hundreds of child entities for every change.
- **Object references across aggregates** leading to lazy-loading chains and multi-aggregate transactions.
- **Repositories per entity** instead of per aggregate root.
- **Skipping domain experts:** inventing the language in the dev team.
- **Tactical patterns without strategic design:** perfect aggregates inside a muddled, shared model.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Value objects | Java records, `@Embeddable` records (Hibernate 6.2+) |
| Domain events from aggregates | Spring Data `@DomainEvents` / `AbstractAggregateRoot.registerEvent()` |
| Reliable event delivery | Spring Modulith event publication registry, transactional outbox |
| Expressing DDD concepts | jMolecules (`@AggregateRoot`, `@ValueObject`, `@Identity`, `@DomainEvent`) with ArchUnit rules |
| Modules per bounded context | Spring Modulith |
| Event Storming / modelling | Miro boards, Context Mapper (DSL for context maps) |

```java
// Value object: immutable, validated, equality by value.
public record Money(BigDecimal amount, Currency currency) {
    public Money {
        Objects.requireNonNull(currency);
        if (amount.signum() < 0) throw new IllegalArgumentException("negative money");
    }
    public Money add(Money other) {
        if (!currency.equals(other.currency)) throw new IllegalArgumentException("currency mismatch");
        return new Money(amount.add(other.amount), currency);
    }
}

// Aggregate root: guards invariants, references others by id, raises events.
@Entity
public class Order extends AbstractAggregateRoot<Order> {
    @EmbeddedId private OrderId id;
    @Embedded private CustomerId customerId;               // by id, not @ManyToOne Customer
    @Enumerated(EnumType.STRING) private OrderStatus status = OrderStatus.DRAFT;
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderLine> lines = new ArrayList<>();
    @Version private long version;

    protected Order() {}                                    // for JPA

    public void addLine(ProductId product, int qty, Money price) {
        requireStatus(OrderStatus.DRAFT);
        if (lines.size() >= 50) throw new DomainException("max 50 lines per order");
        lines.add(new OrderLine(product, qty, price));
    }

    public void submit() {
        requireStatus(OrderStatus.DRAFT);
        if (lines.isEmpty()) throw new DomainException("empty order");
        status = OrderStatus.SUBMITTED;
        registerEvent(new OrderSubmitted(id, total(), Instant.now()));   // published on save()
    }

    public Money total() {
        return lines.stream().map(OrderLine::subtotal).reduce(Money::add).orElseThrow();
    }

    private void requireStatus(OrderStatus expected) {
        if (status != expected) throw new DomainException("order is " + status);
    }
}
```

## 10. Design Checklist

- [ ] Subdomains classified as core, supporting or generic; investment matches
- [ ] Bounded contexts identified (e.g. via Event Storming) and drawn on a context map
- [ ] Ubiquitous language documented per context and used in code
- [ ] Each service/module lies within one bounded context
- [ ] ACLs in front of legacy and third-party models
- [ ] Aggregates small, referencing others by id, one aggregate per transaction
- [ ] Value objects for concepts like money, quantities, identifiers
- [ ] Domain events published reliably (outbox / publication registry)
- [ ] Domain experts involved in modelling sessions

---

## 11. Interview Questions

1. **What is a bounded context?**
   A boundary within which one model and its ubiquitous language are consistent. The same term can mean different things in different contexts.

2. **Entity vs value object?**
   An entity has a lasting identity; a value object is defined only by its attributes and is immutable.

3. **What is an aggregate and why keep it small?**
   A cluster of objects changed as one unit through a root that guards invariants. Small aggregates reduce contention and loading cost.

4. **Why reference other aggregates by id?**
   To avoid loading object graphs and modifying several aggregates in one transaction; it keeps boundaries explicit.

5. **What is an anticorruption layer?**
   A translation layer that converts an external or legacy model into your own so its concepts do not leak into your domain.

6. **Core vs supporting vs generic subdomain?**
   Core is the competitive differentiator (invest most); supporting is specific but not differentiating; generic is a solved problem (buy it).

7. **How does DDD relate to microservices?**
   Bounded contexts are the natural boundaries for services; a service should not span multiple contexts.

8. **How do you keep two aggregates consistent?**
   Domain events and eventual consistency, or a saga for multi-step processes; if they must be immediately consistent, they may be one aggregate.

---

## 12. References

- Eric Evans, *Domain-Driven Design: Tackling Complexity in the Heart of Software* (2003)
- Vaughn Vernon, *Implementing Domain-Driven Design* (2013) and *Effective Aggregate Design* (dddcommunity.org)
- Vaughn Vernon, *Domain-Driven Design Distilled* (2016)
- Vlad Khononov, *Learning Domain-Driven Design* (O'Reilly, 2021)
- Alberto Brandolini, *Introducing EventStorming*
- jMolecules and Spring Modulith documentation
- DDD Crew, *Context Mapping* and *Bounded Context Canvas* (github.com/ddd-crew)
