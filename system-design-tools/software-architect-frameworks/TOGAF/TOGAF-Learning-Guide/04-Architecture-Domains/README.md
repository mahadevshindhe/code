# 04. Architecture Domains

[Back to the guide](../README.md) | [Roadmap, Level 3](../00-Learning-Roadmap/README.md)

TOGAF describes four architecture domains. The [ADM notes](../03-Architecture-Development-Method/README.md) explained *how to run* the phases that develop them. These notes explain *what each domain contains*, and build one worked design for Meridian.

| Domain | Main question | Worked example | ADM phase |
|---|---|---|---|
| [Business](Business-Architecture/README.md) | What must the business be able to do? | Insurance platform business architecture | [B](../03-Architecture-Development-Method/Phase-B-Business-Architecture/README.md) |
| [Data](Data-Architecture/README.md) | What must it know, and who is responsible? | PostgreSQL, Kafka, Redis and a warehouse | [C](../03-Architecture-Development-Method/Phase-C-Information-Systems/data-architecture.md) |
| [Application](Application-Architecture/README.md) | Which applications support it, and how do they interact? | Spring Boot services and an API gateway | [C](../03-Architecture-Development-Method/Phase-C-Information-Systems/application-architecture.md) |
| [Technology](Technology-Architecture/README.md) | What do they run on? | AKS and managed Azure services | [D](../03-Architecture-Development-Method/Phase-D-Technology-Architecture/README.md) |

Read them in this order, because each one uses decisions made in the one before.

## One thread through all four

```mermaid
flowchart TB
    G["Goal G2: customers serve themselves online"]
    G --> B["BUSINESS<br/>Capability: Customer Information<br/>Owner: Head of Customer Service"]
    B --> D["DATA<br/>Entity: Customer<br/>One system of record"]
    D --> A["APPLICATION<br/>Customer Service<br/>API and events"]
    A --> T["TECHNOLOGY<br/>AKS, PostgreSQL, Event Hubs"]
    T -.->|"cost, limits, skills"| A
    A -.->|"what is feasible"| B
```

Test any design by following the solid arrows down and asking "how?", then back up and asking "why?". A technology with no "why" is a candidate for removal. A goal with no "how" is unfinished.

## Concerns that cross every domain

Security, privacy, resilience, cost and sustainability are not separate TOGAF domains. Each appears in all four. Security is an example:

| Domain | Security question |
|---|---|
| Business | Who may approve a payment above the limit? |
| Data | Which fields are sensitive, and who may see them? |
| Application | How does each service check the caller's rights? |
| Technology | How are networks, identities and keys protected? |
