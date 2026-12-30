# 12. Architecture Definition Document

Previous: [Governance model](11-governance-model.md) | [Capstone index](README.md) | Next: [Architecture Decision Records](13-architecture-decision-records.md)

> TOGAF describes the *Architecture Definition Document* as the container for the main architecture content across Business, Data, Application and Technology **[TOGAF]**. This version *links* to the details instead of repeating them. A fact that is stored twice will soon differ.

| | |
|---|---|
| **Programme** | Meridian modernization |
| **Version** | 1.0, approved by the Architecture Board |
| **Owner** | Lead architect |
| **Next review** | Transition 1, 1 April 2028 |

## 1. Summary

Meridian will replace a shared-database landscape with four independent domains: Customer, Product, Policy and Claims. They run as a small number of Spring Boot applications on Azure, and exchange facts as events. The change happens in three useful steps between April 2027 and April 2030. Each can be the last one, if the business decides to stop.

## 2. Decisions and risks to accept

| | |
|---|---|
| **Decide** | The target, three transitions, and money for Transition 1 |
| **Accept** | Some online claims will later prove not to be covered |
| **Accept** | Recovery from a region failure takes up to one hour |
| **Accept** | For about 18 months, old and new systems both cost money |

## 3. Scope, goals, constraints and principles

See the [Architecture Vision](01-architecture-vision.md).

## 4. Baseline

Seven main applications, connected through one Oracle database. See [current state](06-current-state.md).

## 5. Target

| Domain | In one sentence | Details |
|---|---|---|
| Business | Product managers configure, customers serve themselves, one motor operation | [Business](02-business-architecture.md) |
| Data | One owner and one system of record for each fact | [Data](03-data-architecture.md) |
| Application | Four domain applications, APIs for questions, events for facts | [Application](04-application-architecture.md) |
| Technology | Shared Azure platform with three service tiers | [Technology](05-technology-architecture.md) |

The complete picture is in [target state](07-target-state.md).

## 6. Three views for three concerns

**Executive: when do we get value?**

```mermaid
flowchart LR
    A["Today"] --> B["April 2028<br/>one customer record,<br/>critical risk removed"]
    B --> C["November 2028<br/>online claims,<br/>products in weeks"]
    C --> D["April 2030<br/>one motor operation,<br/>old costs end"]
```

**Head of Claims: what happens if PolicyCore is down?**

```mermaid
sequenceDiagram
    actor C as Customer
    participant S as Self-service
    participant L as Claims
    participant E as Event stream
    participant P as Policy
    C->>S: Report an accident
    S->>L: Submit, with a request identifier
    L->>L: Save claim, state RECEIVED
    L-->>C: "Received. We will confirm your cover"
    Note over P: Unavailable at this moment
    P-)E: CoverChanged, after it returns
    E-)L: Update the copy of cover
    L->>L: Check cover for the incident date
    L-->>C: "Cover confirmed"
    Note over L: No result after 15 minutes:<br/>a person reviews the claim
```

**Security: where can customer data be seen?**

| Place | Data | Who | Protection |
|---|---|---|---|
| Customer database | Complete record | Customer service, by role | Private, encrypted, logged |
| Policy and Claims copies | Only needed fields | The same roles for each service | Same |
| Events | Identifiers and few details | Listed consumers | Access for each topic |
| Reporting | Reduced or masked | Analysts | Separate access |
| Logs | None | | Filter and scan |

## 7. Requirements

| Group | IDs | Where |
|---|---|---|
| Business | REQ-014, 027, 031, 040 | [Business](02-business-architecture.md#business-requirements) |
| Quality | REQ-021 to 025, 041 | [Application](04-application-architecture.md#quality-requirements) |
| Recovery | REQ-026: RTO 1 hour, RPO 5 minutes | [Technology](05-technology-architecture.md#service-tiers) |

## 8. Rationale

| Question | Answer | Record |
|---|---|---|
| Why not replace everything with a package? | Agreed-value cover, one large cutover near renewals | ADR-002 |
| Why upgrade a system that will end? | It carries the business for three more years | ADR-013 |
| Why only four services? | Four domain teams | ADR-021 and the board review |
| Why accept claims without a cover check? | Accidents do not wait for our nightly processing | ADR-018 |

## 9. Gaps, roadmap and migration

[Gap analysis](08-gap-analysis.md), [roadmap](09-roadmap.md) and [migration strategy](10-migration-strategy.md).

## 10. What we do not know yet

| Question | Who finds out | By |
|---|---|---|
| How good are Northway's customer addresses? | Data Steward | First month of WP2 |
| Can Policy publish old cover dates completely? | Policy Solution Architect | Second month of WP5 |
| Will Legal agree to a two-week approval? | Head of Product | March 2028 |
| How many Northway contracts have individual terms? | Head of Northway | Before WP4 design ends |

> **Why:** this section earns more trust than any other. Readers know that there are open questions. They want to see that *you* know which.
