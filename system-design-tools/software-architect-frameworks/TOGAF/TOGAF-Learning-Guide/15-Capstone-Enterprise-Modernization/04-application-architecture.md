# 4. Application Architecture

Previous: [Data Architecture](03-data-architecture.md) | [Capstone index](README.md) | Next: [Technology Architecture](05-technology-architecture.md)

**ADM phase:** C. Background: [Application Architecture note](../03-Architecture-Development-Method/Phase-C-Information-Systems/application-architecture.md)

## Target components

| Component | Responsibility | Structure | Tier |
|---|---|---|---|
| **Self-service** | Customer web interface | Web application | 1 |
| **BrokerPortal** | Broker interface | Existing, moved to App Service | 2 |
| **API gateway** | Entry, limits, token check | Product (API Management) | 1 |
| **Customer** | Customer record and matching results | Service | 2 |
| **Product** | Configure, approve and publish products | Modular application | 2 |
| **Policy** | Quotation, policies, renewals, cover history | Modular application | 1 |
| **Claims** | Intake, assessment, decision | Service. ClaimsDesk screens call it | 1 for intake, 2 for assessment |
| **Billing adapter** | Translate events to nightly files | Small service | 2 |
| **Reporting** | Regulatory and management reports | Data platform | 3 |

Four main domain services, one for each data owner. This is a domain-driven design with *few* services, because there are four domain teams.

## How they communicate

```mermaid
flowchart TB
    CW["Self-service"] --> GW["API gateway"]
    BP["BrokerPortal"] --> GW
    GW --> CU["Customer"]
    GW --> PO["Policy"]
    GW --> CL["Claims"]
    PM["Product managers"] --> PR["Product"]
    PR -.->|"events"| ES["Kafka event stream"]
    CU -.->|"events"| ES
    PO -.->|"events"| ES
    CL -.->|"events"| ES
    ES -.->|"copies"| PO
    ES -.->|"copies"| CL
    ES -.-> BA["Billing adapter"]
    BA -->|"nightly file"| BH["BillingHub"]
    ES -.-> RP["Reporting"]
```

Notice what is missing: there are no direct calls between the four domain services on the paths that customers use. Each one works with its own data and copies.

## Rules for interaction

| Situation | Use |
|---|---|
| A person needs an answer now | API, with a timeout |
| Something happened that others may need | Event, through an outbox |
| Data of another domain is needed often | Local copy, updated by events |
| Old or external system | Adapter |

## Inside a service

```mermaid
flowchart LR
    IN["REST, events"] --> UC["Use cases and<br/>business rules"]
    UC --> PT["Ports"]
    DB["PostgreSQL adapter"] -.->|"implements"| PT
    EV["Event adapter<br/>with outbox"] -.->|"implements"| PT
```

Rules do not depend on Spring, SQL or Kafka. ArchUnit and Spring Modulith check this in each build.

## What happens to today's applications

| Application | Decision | Final step |
|---|---|---|
| PolicyCore | Reduce, then switch off | Policies move at renewal during 2029. Read-only at the end of WP6, off in WP7 |
| ClaimsDesk | Refactor | Screens stay, and use Claims |
| Northway Motor | Migrate, then retire | Off in WP7 |
| BillingHub | Keep, with an adapter | |
| BrokerPortal | Keep, change its interface | |
| CustomerWeb | Replace with self-service | Off at Transition 2 |
| ReportMart | Move to the new reporting source | Jobs moved one by one |

> **A gap closed here.** The earlier notes describe PolicyCore as "shrinking", and do not say when it ends. A shrinking system without an end date is a permanent system. This capstone decides it: [ADR-024](13-architecture-decision-records.md#adr-024-move-policies-at-renewal).

## Security in the applications

- Each service checks the token *and* whether this user may see this record.
- Services use workload identities, and have no stored passwords.
- Product rules are structured data, never code entered by users ([board review](../07-Architecture-Governance/04-worked-board-review.md)).
- One person proposes and another approves claims above a set amount.

## Quality requirements

| ID | Requirement | Measure |
|---|---|---|
| REQ-021 | Online claim submission is available | 99.9% each month |
| REQ-022 | Submission is quick | 95% within 1 second, at 200 requests per second |
| REQ-023 | It works when PolicyCore is down | Claim accepted |
| REQ-024 | Cover changes reach Claims | 99% within 60 seconds |
| REQ-025 | A repeated submission creates one claim | No duplicates |
| REQ-041 | Quotation works when Product is down | Quotes use the local copy |
