# Module 08 – Architecture Styles

How to shape a system's code and deployables: one deployable or many (monolith, modular monolith, microservices, serverless), which way dependencies point inside a codebase (layered, hexagonal, clean), how to find boundaries in the business (domain-driven design), and how to store and read data when history and read scale matter (event sourcing and CQRS).

This module is **notes only**: each topic has a `README.md` with the concept, Mermaid diagrams, worked scenarios, trade-offs, anti-patterns, short Java / Spring snippets, a design checklist and interview questions. There is no Maven build here yet. GitHub, GitLab and IntelliJ render the Mermaid diagrams directly.

| # | Topic | What you'll be able to do |
|---|---|---|
| 1 | [Monolith and Modular Monolith](monolith-and-modular-monolith) | Structure a monolith into enforced modules with Spring Modulith; know when to extract a service |
| 2 | [Layered Architecture](layered-architecture) | Place responsibilities in the right layer, enforce layer rules, spot the sinkhole and anemic-model traps |
| 3 | [Hexagonal Architecture](hexagonal-architecture) | Isolate the core behind ports and adapters; test use cases without infrastructure |
| 4 | [Clean Architecture](clean-architecture) | Apply the Dependency Rule across rings; choose how strict to be per module |
| 5 | [Domain-Driven Design](domain-driven-design) | Find bounded contexts, draw a context map, design small aggregates |
| 6 | [Microservices](microservices) | Decide whether to split, cut services along contexts, pick sync vs async, list the platform needed |
| 7 | [Event Sourcing and CQRS](event-sourcing-and-cqrs) | Separate read and write models, store events, build projections, evolve event schemas |
| 8 | [Serverless](serverless) | Choose FaaS vs containers, handle Java cold starts, avoid retry and connection pitfalls |

**Suggested order:** 2 → 3 → 4 → 5 → 1 → 6 → 7 → 8. First how code inside one application is organised, then how to find business boundaries, then how those boundaries become modules or services, ending with specialised styles.

## Two axes, not one list

Architecture styles answer two different questions. Most real systems combine one answer from each.

```mermaid
flowchart LR
    subgraph Deploy["How many deployables? (system topology)"]
        direction TB
        M["Monolith"] --> MM["Modular monolith"] --> MS["Microservices"]
        MS --> SL["Serverless functions"]
    end
    subgraph Code["Which way do dependencies point? (code structure)"]
        direction TB
        L["Layered:<br/>domain → persistence"] --> H["Hexagonal / Clean:<br/>everything → domain"]
    end
    DDD["Domain-Driven Design:<br/>where the boundaries are"] -.-> Deploy
    DDD -.-> Code
    ES["Event Sourcing / CQRS:<br/>how one context stores and reads"] -.-> Code
```

Examples of combinations:

| System | Topology | Code structure | Data |
|---|---|---|---|
| Internal admin tool | Monolith | Layered | CRUD |
| Growing SaaS product | Modular monolith | Hexagonal in the core modules, layered elsewhere | CRUD + CQRS read models |
| Large org with many teams | Microservices | Clean/hexagonal per service | Outbox events; ES in the ledger service |
| Image pipeline, webhooks | Serverless | Thin handlers + plain classes | Managed services |

## How the code-structure styles relate

```mermaid
flowchart TB
    subgraph Layered
        direction TB
        LP[Presentation] --> LS[Service] --> LD[Domain] --> LR[Persistence]
    end
    subgraph HexClean["Hexagonal / Clean / Onion"]
        direction TB
        HA["Adapters: web, DB, broker"] --> HU["Use cases + ports"] --> HD["Domain"]
    end
```

| | Layered | Hexagonal | Clean |
|---|---|---|---|
| Domain depends on persistence? | Yes | No: persistence implements a port | No: gateway interface in use-case ring |
| Main vocabulary | Layers | Ports, adapters, driving/driven | Entities, use cases, adapters, frameworks |
| Ceremony | Low | Medium | Medium–high |
| Best for | CRUD, simple rules | Real business rules, several entry points | Long-lived core domains |

## Choosing a style

```
How many teams need to release independently?
├─ one or two ───────────────────────────────► modular monolith
└─ many, blocked by a shared release train
   ├─ platform (CI/CD, observability, on-call) in place? ──► microservices along bounded contexts
   └─ not yet ─────────────────────────────────────────────► modular monolith, build the platform first

Is the workload event-triggered, spiky, short-lived?
└─ yes ─► serverless (FaaS or serverless containers) for that part

How complex are the business rules in this module?
├─ CRUD / reporting ───────────► layered, transaction scripts
├─ real invariants ────────────► hexagonal + rich domain model
└─ core domain, long-lived ────► clean/hexagonal + DDD tactical patterns

Do you need full history, audit or very different read shapes?
├─ different read shapes only ─► CQRS with read models (no event sourcing)
└─ history is the product ─────► event sourcing + CQRS, in that context only
```

Three rules hold throughout: **find boundaries before choosing a topology**, **point dependencies at the business rules**, and **pay for complexity only where the domain demands it**.

## Related modules

- [Event-Driven Architecture](../06-messaging-and-streaming/event-driven-architecture) and [Transactional Outbox](../06-messaging-and-streaming/transactional-outbox): how modules and services exchange events reliably
- [Saga Pattern](../07-distributed-systems/saga-pattern) and [Idempotency](../07-distributed-systems/idempotency): consistency once data is split across services
- [Module 09 – Microservices Patterns](../09-microservices-patterns): gateway, resilience, configuration and strangler-fig migration
- [C4 Model Diagrams](../16-architect-practice/c4-model-diagrams) and [ADRs](../16-architect-practice/architecture-decision-records): documenting the style you chose and why
