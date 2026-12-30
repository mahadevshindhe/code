# 7. Target-State Architecture

Previous: [Current-state architecture](06-current-state.md) | [Capstone index](README.md) | Next: [Gap analysis](08-gap-analysis.md)

**ADM phases:** B, C, D (target). **Date:** 1 April 2030.

## One picture

```mermaid
flowchart TB
    subgraph CH["Channels"]
        SS["Self-service"]
        BP["BrokerPortal"]
        ST["Staff screens"]
    end
    subgraph DO["Domains, each with its own data"]
        CU["Customer"]
        PR["Product"]
        PO["Policy<br/>with Quotation"]
        CL["Claims"]
    end
    subgraph SH["Shared platform"]
        ES["Kafka event stream"]
        PL["AKS, PostgreSQL, Redis,<br/>pipeline, observability, identity"]
    end
    CH -->|"APIs"| DO
    DO <-->|"facts"| ES
    ES --> RP["Reporting"]
    ES --> BA["Billing adapter"]
    BA --> BH["BillingHub<br/>unchanged"]
    PL -.->|"supports"| DO
```

## What will be true

| Domain | Statement | How to check it |
|---|---|---|
| **Business** | A product manager launches a standard product without a developer | Launch records |
| **Business** | There is one motor operation, with standard and agreed-value products | Organization, contracts |
| **Data** | Each main fact has one owner and one system of record | Access report: no direct reads |
| **Application** | Each domain team releases without waiting for another | Release history |
| **Technology** | Every critical runtime has vendor support for at least 12 months | Weekly check |
| **Security** | No stored passwords between services | Scan |
| **Operations** | Region recovery within one hour | Rehearsal twice a year |

Each line can be found *false*. This is what makes it a target and not a wish.

## Before and after

| | Current | Target |
|---|---|---|
| Launch a product | 9 months | 11 weeks by technology, 6 with a new approval process |
| Service online | Mostly phone | 80% |
| Releases | 4 a year, together | Weekly or more often, for each team |
| Writers of customer data | 4 | 1 |
| Motor platforms | 2 | 1 |
| Databases shared between domains | 1 for everything | 0 |
| Discovery of a problem | Customers call | Alert within 5 minutes |

## What does not change

BillingHub, assessment methods, brokers as a main channel, and payment through a nightly file.

## What is deliberately not included

| Idea | Reason | Reconsider when |
|---|---|---|
| A service for each capability | Four teams cannot run twenty services | The number of teams doubles |
| Active in two regions | One hour of recovery is acceptable to the business | The cost of an hour rises |
| Service mesh | No present need | Policy between services becomes too complex |
| Data mesh | One reporting team is enough | Its waiting time exceeds four weeks |
| Usage-based insurance | Changes a basic assumption about price | A new ADM cycle |

A list like this saves many meetings. It shows that these were considered, and when to discuss them again.
