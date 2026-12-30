# 15. Capstone: Modernizing Meridian Insurance

[Back to the guide](../README.md) | [Roadmap, Level 7](../00-Learning-Roadmap/README.md)

This is the complete architecture for the whole Meridian programme. Earlier modules showed single pieces. Here the 14 outputs form one connected set.

Meridian is fictional. All names, figures and dates are invented for teaching.

## The situation

| Today | Goal |
|---|---|
| Java 8 monolith on a traditional application server | Java 21/25 and Spring Boot |
| One shared Oracle database | PostgreSQL, with one owner for each fact |
| Point-to-point integration and nightly files | API gateway and events through Kafka |
| Limited monitoring | Central observability |
| Manual deployment | CI/CD with automated tests |
| Security and scaling problems | Zero Trust direction, Kubernetes on Azure, Redis for fast copies |

## The outputs

| # | Output | ADM phase |
|---|---|---|
| 1 | [Architecture Vision](01-architecture-vision.md) | Preliminary, A |
| 2 | [Business Architecture](02-business-architecture.md) | B |
| 3 | [Data Architecture](03-data-architecture.md) | C |
| 4 | [Application Architecture](04-application-architecture.md) | C |
| 5 | [Technology Architecture](05-technology-architecture.md) | D |
| 6 | [Current-state architecture](06-current-state.md) | B, C, D |
| 7 | [Target-state architecture](07-target-state.md) | B, C, D |
| 8 | [Gap analysis](08-gap-analysis.md) | B, C, D, E |
| 9 | [Architecture roadmap](09-roadmap.md) | E, F |
| 10 | [Migration strategy](10-migration-strategy.md) | E, F |
| 11 | [Governance model](11-governance-model.md) | Preliminary, G, H |
| 12 | [Architecture Definition Document](12-architecture-definition-document.md) | All |
| 13 | [Architecture Decision Records](13-architecture-decision-records.md) | All |
| 14 | [Architecture review checklist](14-review-checklist.md) | G |

## How the outputs depend on each other

```mermaid
flowchart TB
    V["1 Vision"] --> CS["6 Current state"]
    V --> BA["2 Business"]
    BA --> DA["3 Data"]
    BA --> AA["4 Application"]
    DA --> TA["5 Technology"]
    AA --> TA
    TA --> TS["7 Target state"]
    CS --> GA["8 Gaps"]
    TS --> GA
    GA --> RM["9 Roadmap"]
    GA --> MS["10 Migration"]
    RM --> GV["11 Governance<br/>14 Checklist"]
    MS --> GV
    TS --> ADD["12 Architecture<br/>Definition Document"]
    GA --> ADD
    ADR["13 Decisions"] -.-> ADD
```

Real work goes back and forth. The arrows show which output needs which, and not a strict order of work.

## Trace one goal through everything

| Step | G2: 80% of service requests online |
|---|---|
| Vision | Customers report claims at any time |
| Business | Claims Intake changes from phone only to online and phone |
| Data | Claims owns the Claim record |
| Application | Claims Service, separate from PolicyCore |
| Technology | Tier 1, six pods over three zones |
| Gap | Online intake: *new*. Direct table access: *removed* |
| Roadmap | WP5, complete by 15 November 2028 |
| Decision | ADR-018, accept first and check later |
| Evidence | REQ-023, claim accepted while PolicyCore is down |

Do the same for G1 and G3. If you find a break in the chain, you have found something to improve.

## Your turn

Reading an example is not the same as making one. Produce the same 14 outputs for this company:

> **Halden Parts** (fictional) sells industrial spare parts to 42,000 business customers in three countries. *OrderMax*, a Java 8 monolith on Oracle, handles catalogue, prices, stock, orders and the web shop. It exchanges files with a warehouse package, a finance package and four carriers. It is released four times a year, with nine hours of downtime. Monday mornings are slow. About 9% of orders promise stock that is not there.
>
> **Goals:** wrong stock promises below 1%, weekly releases, and 65% of orders through digital channels, from 35% today.

**Suggested limits:** two weeks of evenings, 25 pages, no more than eight ADRs.

### Score your work

| Question | Points |
|---|---|
| Can every work package be traced to a goal? | 15 |
| Does each transition stand on its own? | 15 |
| Is it clear who owns each main data entity? | 10 |
| Does each hard decision show rejected options? | 15 |
| Are quality requirements measurable? | 10 |
| Is there a tested way back for each cutover? | 10 |
| Is there money and a date for switching things off? | 10 |
| Would an executive understand page one? | 10 |
| Did you say what you do *not* know? | 5 |
| **Total** | **100** |

**Exit check:** present it in 20 minutes to another architect, and answer their questions for 20 more. They should try to break it.
