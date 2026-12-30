# Phase C: Information Systems Architectures

Previous: [Phase B: Business Architecture](../Phase-B-Business-Architecture/README.md) | [ADM overview](../README.md) | Next: [Phase D: Technology Architecture](../Phase-D-Technology-Architecture/README.md)

Phase C describes the data and applications needed to support the Target Business Architecture. It has two parts:

1. [Data Architecture](data-architecture.md): what information the business needs, who owns it and how it moves.
2. [Application Architecture](application-architecture.md): which applications are needed, what each is responsible for and how they interact.

## Which comes first?

TOGAF allows either order **[TOGAF]**. In practice you move between them.

| Start with | When |
|---|---|
| **Data** | Ownership is unclear, records conflict, or regulation centres on data |
| **Applications** | You are adopting packages, whose data model largely comes with them |

Meridian starts with data, because the lack of a customer record owner blocks two of its three goals.

## Objectives of the phase

1. Develop Target Data and Application Architectures that enable the Business Architecture and the vision.
2. Identify candidate roadmap components from the gaps.

Both parts follow the nine-step pattern described in [Phase B](../Phase-B-Business-Architecture/README.md#activities).

## How the two parts fit together

```mermaid
flowchart LR
    CAP["Business capability<br/>Customer Information"] --> DE["Data entity<br/>Customer"]
    CAP --> AP["Application component<br/>Customer Service"]
    AP -->|"is the authority for"| DE
    AP -->|"publishes"| EV["Customer events"]
    EV --> OT["Claims, Policy,<br/>Self-service"]
```

The shared result is the **Application/Data matrix**, which shows what each application does with each entity. If two applications create the same entity, you have found an ownership problem.
