# 1. Architecture Vision

[Capstone index](README.md) | Next: [Business Architecture](02-business-architecture.md)

| | |
|---|---|
| **ADM phase** | Preliminary and A |
| **Sponsor** | CIO, with the COO as business co-sponsor |
| **Status** | Approved, version 1.0 |

## Decision requested

Approve the direction below, and fund **Transition 1** (WP1 to WP3, 4.7 million euros). Later work is released only when evidence supports it.

## The problem

New products take nine months, because every rule is in code and every change waits for one large release. Customers cannot see all their policies, because four applications keep their own version of the customer. Critical systems run on unsupported software.

## The vision

> Within three years, Meridian customers see every policy in one place and report claims at any hour. Product managers launch a standard product in six weeks. No critical system runs on unsupported software.

## Goals

| ID | Goal | Today | Target |
|---|---|---|---|
| G1 | Launch products faster | 9 months | 6 weeks |
| G2 | One view and online service | Mainly phone | 80% of service requests online |
| G3 | Reduce operational risk | Java 8, unsupported server | No critical system on unsupported software |

## Scope

| In | Out |
|---|---|
| Policy, claims, customer, products, Northway motor | Replacing BillingHub |
| Integration and reporting affected by these | Finance and HR systems |

## Solution concept

```mermaid
flowchart LR
    CU["Customers"] --> SS["Self-service"]
    BR["Brokers"] --> BS["Broker sales"]
    SS --> CV["Single customer view"]
    BS --> PC["Product configuration"]
    BS --> CV
    PC --> PA["Policy administration"]
    CV --> PA
    CV --> CL["Claims"]
    PA --> BL["Billing<br/>(unchanged)"]
    CL --> BL
```

## Principles

| Principle | What it decides here |
|---|---|
| **One Source for Each Fact** | No application changes data that another one owns |
| **Buy the Common, Build the Different** | Buy matching and letters. Build products and claims |
| **Changes Can Be Released Independently** | No shared database between products |

## Main stakeholders

| Stakeholder | Concern | How we work with them |
|---|---|---|
| COO | Service and disruption | Co-sponsor, board chair through a delegate |
| CFO | Cost and proof | Funding decision at each transition |
| Head of Claims | Independence from Policy releases | Owner of WP5 results |
| Head of Policy Operations | Safe renewals in January | Agrees every cutover date |
| Head of Northway | Future of the classic car product | Defines agreed-value requirements |
| Compliance | Data location and retention | Reviews data design early |
| Delivery teams | Clear limits and quick answers | Contract, answers in two days |

## Constraints and assumptions

| ID | Content |
|---|---|
| CON-03 | Customer data stays in approved regions |
| CON-05 | No major cutover from December to February |
| ASM-07 | Storm demand is at most ten times the normal rate |
| ASM-08 | The Policy team can publish historical cover dates |

## Main risks

| Risk | Initial | Response | Residual |
|---|---|---|---|
| Northway customer data is too poor to match | High | Trial in WP2, manual review for uncertain cases | Medium |
| The two PolicyCore experts are overloaded or leave | High | Record behaviour in tests, train others | Medium |
| The old and new worlds run together forever | High | Switching off is its own work package, with protected money | Low |
| Staff cannot absorb the change | Medium | Combine changes, with quiet periods between them | Low |

## How we will know

| Measure | First sign | Final |
|---|---|---|
| Launch time | Changes made without a developer | Weeks from idea to sale |
| Online service | Claims submitted online | Share of all requests |
| Risk | Systems without support | Zero critical |

> **Why this document is short:** its reader is an executive who must decide. Everything else is linked.
