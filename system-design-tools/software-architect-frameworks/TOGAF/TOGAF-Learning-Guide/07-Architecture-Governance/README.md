# 07. Architecture Governance

[Back to the guide](../README.md) | [Roadmap, Level 4](../00-Learning-Roadmap/README.md)

Governance is how an organization makes sure that architecture decisions are made well, followed, and changed when they should be. [Phase G](../03-Architecture-Development-Method/Phase-G-Implementation-Governance/README.md) showed it within one project. These notes cover the permanent structure around it.

1. [Governance and the Architecture Board](01-governance-and-architecture-board.md): who decides, and with what authority.
2. [Standards, compliance and contracts](02-standards-compliance-contracts.md): how expectations are set and checked.
3. [Decisions, exceptions and technical debt](03-decisions-exceptions-technical-debt.md): how departures are recorded and ended.
4. [Worked review: a Spring Boot microservices proposal](04-worked-board-review.md): a full board session, from submission to decision.

## The whole loop

```mermaid
flowchart LR
    P["Principles<br/>and standards"] --> D["Decisions<br/>and designs"]
    D --> C["Compliance<br/>checks"]
    C -->|"conforms"| R["Release"]
    C -->|"departs"| E["Exception<br/>with an end date"]
    E --> R
    E -->|"repeated"| P
    R --> M["Measure<br/>results"]
    M --> P
```

The two arrows that return to *Principles and standards* are what separate governance from control. Rules that never learn become obstacles.
