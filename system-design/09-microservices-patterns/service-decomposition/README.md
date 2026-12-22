# Service Decomposition

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Service decomposition is deciding **where to cut** a system into services. A good cut puts things that change together inside one service (**high cohesion**) and leaves few, stable contracts between services (**loose coupling**).

[Microservices](../../08-architecture-styles/microservices) covers whether to split at all. This page covers how to find the cuts, test them on paper, and divide the data.

```mermaid
flowchart LR
    A["1. Understand the domain<br/>event storming"] --> B["2. Group into<br/>bounded contexts"]
    B --> C["3. Propose<br/>candidate services"]
    C --> D["4. Test the cuts<br/>use cases, coupling, data"]
    D -->|"too chatty or<br/>shared transactions"| B
    D -->|"cuts hold"| E["5. Assign owners<br/>and define contracts"]
```

### Strategies

| Strategy | Cut along | Strength | Weakness |
|---|---|---|---|
| **Business capability** | What the business does: pricing, billing, fulfilment | Stable; the business changes slower than its processes | Needs good business knowledge |
| **Subdomain / bounded context** ([DDD](../../08-architecture-styles/domain-driven-design)) | Where the language and model change | Clear models, natural contracts | Takes time with domain experts |
| **Volatility** | Parts that change at different rates | Isolates churn | Rates change over time |
| **Quality attribute** | Different scaling, security or availability needs | Pays for itself quickly | Can split a cohesive domain |
| **Team** | What one team can own | Fits Conway's Law | Reorganisations break it |
| **Technical layer** | UI, logic, data | None at service level | Every feature crosses every service |

Start with capabilities or contexts. Use volatility, quality attributes and team structure to refine the result. Never cut by technical layer.

## 2. Why It Matters for an Architect

- **It is the most expensive decision to reverse.** Changing a library takes days. Moving a boundary means moving data, contracts and team ownership.
- **It decides runtime behaviour.** Boundaries determine how many network hops a request takes, so they set latency and availability.
- **It decides where transactions end.** Each cut through a business invariant turns a local transaction into a [saga](../../07-distributed-systems/saga-pattern).
- **It decides team autonomy.** If a typical feature touches three services owned by three teams, the split has added cost without adding independence.

## 3. Scenario: From Event Storming to Candidate Services

Event storming puts domain experts and engineers in front of a wall. They write **domain events** (past tense) in time order, add the commands that cause them, then look for places where language, ownership or timing changes.

```mermaid
flowchart TB
    subgraph Ordering
        C1["Place order"] --> E1(["Order placed"])
    end
    subgraph Inventory
        C2["Reserve stock"] --> E2(["Stock reserved"])
    end
    subgraph Payments
        C3["Charge customer"] --> E3(["Payment captured"])
    end
    subgraph Shipping
        C4["Dispatch parcel"] --> E4(["Parcel shipped"])
    end
    E1 -.->|"pivotal event"| C2
    E2 -.-> C3
    E3 -.->|"pivotal event"| C4
```

**Clues that you have crossed a boundary:**

| Clue | Example |
|---|---|
| A word changes meaning | "Product" is a description and images in Catalog, but a weight and size in Shipping |
| Different experts answer the questions | The warehouse manager vs the finance controller |
| A pivotal event | After "Payment captured", a different department takes over |
| Work can wait | Shipping can start minutes later; stock reservation cannot |

## 4. Scenario: Testing a Cut on Paper

Draw the most important use cases across the candidate services **before** building. Suppose someone proposes one service per entity:

```mermaid
sequenceDiagram
    participant U as Client
    participant O as Order service
    participant L as OrderLine service
    participant P as Price service
    participant D as Discount service
    U->>O: place order
    O->>L: create 5 lines
    L->>P: price each line
    P->>D: discount each line
    D-->>P: discounts
    P-->>L: prices
    L-->>O: lines
    O-->>U: order total
    Note over O,D: One use case, 3 synchronous hops,<br/>4 services that change together
```

`Order` and `OrderLine` share an invariant (total = sum of lines), so they belong together. Price and discount rules change together, so they do too. The revised cut:

```mermaid
sequenceDiagram
    participant U as Client
    participant O as Ordering
    participant P as Pricing
    participant K as Broker
    U->>O: place order
    O->>P: quote(all lines)
    P-->>O: priced quote, valid 15 min
    O->>O: save order and lines in one transaction
    O-->>U: order accepted
    O-)K: OrderPlaced
```

### Scoring a boundary

| Test | Healthy | Warning |
|---|---|---|
| Services touched by a typical feature | 1 | 3 or more |
| Synchronous hops for a key request | 0–2 | More than 2 |
| Invariants crossing the boundary | None | Any that must hold immediately |
| Calls between two services per request | 1, coarse-grained | Many, or in a loop |
| Dependency direction | One way | Cyclic (A calls B calls A) |
| Does it work when its neighbour is down? | Degraded but useful | Completely stopped |

For existing code, version control provides evidence. Files that keep appearing in the same commits are coupled, whatever the package diagram says. This is called **change coupling** or co-change analysis.

## 5. Scenario: How Small Is Too Small?

Ford, Richards et al. describe granularity as a balance between forces that push services apart and forces that pull them together.

```mermaid
flowchart TB
    subgraph Apart["Disintegrators: reasons to split"]
        direction TB
        D1["Different scaling needs"]
        D2["Different change rates"]
        D3["Fault isolation"]
        D4["Stricter security, e.g. card data"]
        D5["Unrelated responsibilities"]
    end
    subgraph Together["Integrators: reasons to keep together"]
        direction TB
        I1["Needs one ACID transaction"]
        I2["Constant chatter"]
        I3["Tightly related data"]
        I4["Always changed together"]
    end
    Apart <-->|"granularity<br/>decision"| Together
```

**Example.** Should a Notification service be split into Email, SMS and Push?

- *For:* SMS has a strict provider limit and fails often; email volume is 50 times higher.
- *Against:* All three share templates, user preferences and opt-out rules, and change together.
- *Decision:* Keep one service. Give each channel its own queue and [bulkhead](../retry-timeout-bulkhead). This achieves the isolation without the extra deployables.

If unsure, choose the **larger** service. Splitting a cohesive, modular service later is easier than merging two services with separate data stores.

## 6. Scenario: Splitting the Data

Code is the easy part. The shared database is where most decompositions stall.

```mermaid
flowchart TB
    subgraph Before
        M["Monolith"] --> DB[("One schema<br/>orders JOIN customers JOIN products")]
    end
    subgraph After
        O["Ordering"] --> ODB[("orders<br/>+ customer_id<br/>+ product snapshot")]
        C["Customer"] --> CDB[("customers")]
        P["Catalog"] --> PDB[("products")]
        C -.->|"CustomerUpdated"| O
        P -.->|"ProductChanged"| O
    end
    Before ==> After
```

| What the monolith relied on | Replacement |
|---|---|
| Foreign key to another module's table | Store the ID only; validate at write time and tolerate missing references |
| Join for display | API composition in a [BFF](../api-gateway-and-bff), or a local copy kept up to date by events |
| Join for reporting | Stream into a warehouse or a read model |
| Transaction across modules | Saga, or move the boundary so the transaction is local again |
| Shared reference data (countries, currencies) | Versioned library or config, or a small service with aggressive caching |
| Shared mutable table | Choose **one owner**; everyone else uses its API or events |

A **snapshot** is often more correct than a reference. An order must show the price and product name *at the time of purchase*, not today's.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Coarse vs fine services | Local transactions, fewer hops; larger blast radius | Independent scaling and release; more network and operations |
| By capability vs by entity | Cohesive behaviour and data | Looks tidy but gives anemic, chatty CRUD services |
| Duplicate data vs call the owner | Fast and available, but stale | Fresh, but coupled at runtime |
| Orchestrating service vs choreography | Visible workflow, one place to change | Looser coupling, flow is harder to see |
| Split upfront vs extract gradually | Parallel team start; high risk of wrong cuts | Learn first; needs modular discipline |

## 8. Anti-patterns

- **Entity services:** `CustomerService`, `AddressService`, `PhoneService`. Logic ends up in callers.
- **Layer services:** a "data access service" that everyone calls and everyone must change.
- **God service:** `OrderService` that absorbs everything mentioning an order.
- **Shared database "for now":** the temporary coupling that never leaves.
- **Cyclic dependencies:** neither service can be deployed or tested alone.
- **Splitting by headcount:** creating services because there are teams to fill, not because the domain has seams.
- **Shared domain JAR:** a common `Customer` class compiled into every service forces lockstep releases.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Prove boundaries before extracting | [Spring Modulith](../../08-architecture-styles/monolith-and-modular-monolith) modules and `verify()` |
| Enforce package rules | ArchUnit |
| Find change coupling | `git log --name-only`, CodeScene, code-maat |
| Contracts between services | OpenAPI, Protobuf, Spring Cloud Contract, Pact |
| Reliable events across a new boundary | [Transactional outbox](../../06-messaging-and-streaming/transactional-outbox), Debezium |

A modular monolith can express the future service contract today. The module exposes a narrow API and events and hides everything else:

```java
// com.shop.pricing: the only types other modules may use
public interface PricingApi {
    Quote quote(List<QuoteLine> lines);   // coarse-grained: one call for all lines
}
public record QuoteLine(String sku, int quantity) {}
public record Quote(UUID quoteId, BigDecimal total, Instant validUntil) {}

// com.shop.pricing.internal: rules, entities and repositories stay hidden here
```

If Pricing later becomes a service, `PricingApi` gets an HTTP implementation. Callers still need timeouts and error handling added, because the call can now fail.

## 10. Design Checklist

- [ ] Each service is named after a capability, not an entity or layer
- [ ] Its purpose fits in one sentence without "and"
- [ ] The top 5–10 use cases were drawn across the services
- [ ] Every invariant that must hold immediately lives inside one service
- [ ] Every table has exactly one owner
- [ ] No cyclic dependencies between services
- [ ] Each service has one owning team
- [ ] Behaviour is defined for when each neighbour is unavailable
- [ ] The rationale and rejected alternatives are recorded in an [ADR](../../16-architect-practice/architecture-decision-records)

---

## 11. Interview Questions

1. **How would you decompose a monolith?**
   Map the domain with event storming, find bounded contexts, propose services by capability, test them against key use cases and data ownership, then extract gradually with the [strangler fig](../strangler-fig-migration) pattern.

2. **Business capability vs subdomain: what is the difference?**
   Capabilities come from what the organisation does; subdomains come from analysing the problem space and its language. They often lead to similar services.

3. **How do you know a service is too small?**
   It cannot complete useful work without synchronous calls, it always changes with a neighbour, or it needs a saga for what used to be one simple transaction.

4. **Two services need the same data. What do you do?**
   Pick one owner. The other calls its API if it needs fresh data, or keeps an event-fed copy if it can accept stale data. If both write it, the boundary is probably wrong.

5. **How do you replace a cross-module join?**
   API composition for small results, a denormalised read model for frequent or large queries, and a warehouse for reports.

6. **Why are entity services an anti-pattern?**
   They separate data from behaviour, so business operations span many services and every caller reimplements the rules.

7. **You discover a boundary is wrong. What next?**
   Merge or move it rather than adding more synchronous calls. Put the new API in front, move the data with one clear owner, migrate consumers, then remove the old path.

---

## 12. References

- Sam Newman, *Building Microservices* (2nd ed., 2021), chapters on modelling and splitting
- Sam Newman, *Monolith to Microservices* (2019)
- Chris Richardson, *Microservices Patterns* (2018), chapter 2; microservices.io, *Decompose by business capability* and *Decompose by subdomain*
- Neal Ford, Mark Richards, Pramod Sadalage, Zhamak Dehghani, *Software Architecture: The Hard Parts* (2021)
- Alberto Brandolini, *Introducing EventStorming*
- Eric Evans, *Domain-Driven Design* (2003)
