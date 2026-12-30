# 6. Current-State Architecture

Previous: [Technology Architecture](05-technology-architecture.md) | [Capstone index](README.md) | Next: [Target-state architecture](07-target-state.md)

**ADM phases:** B, C, D (baseline). It describes only what a decision needs.

## Applications and connections

```mermaid
flowchart LR
    BP["BrokerPortal<br/>Spring Boot 2"] -->|"private API"| PC["PolicyCore<br/>Java 8 monolith"]
    CW["CustomerWeb<br/>Java 8"] -->|"direct SQL"| DB[("Shared Oracle<br/>database")]
    PC --> DB
    CD["ClaimsDesk<br/>Java 8"] -->|"direct SQL"| DB
    PC -->|"nightly file"| BH["BillingHub<br/>package"]
    DB -->|"batch extract"| RM["ReportMart"]
    NW["Northway Motor<br/>.NET"] --> NDB[("SQL Server")]
    NDB -->|"monthly extract"| RM
```

The diagram shows seven applications. Its most important part is the *database in the middle*. It is the real integration layer, although nobody designed it as one.

## Assessment

| Area | Finding | Effect on goals |
|---|---|---|
| **Business** | Two motor operations. Product changes need developers | G1 |
| **Data** | Four writers for Customer. No deletion. Rules are in code | G1, G2 |
| **Application** | Direct SQL between applications. One release for everything | G1, G2 |
| **Technology** | Java 8 and an application server without support | G3 |
| **Operations** | Server checks only. Problems are reported by users | G2, G3 |
| **Delivery** | Manual deployment, four releases a year | G1 |
| **Security** | Shared accounts, passwords in files, flat network | G3 |
| **Scaling** | Larger server only. Slow in the January renewals and after storms | G2 |

## What works well

A fair description includes strengths, because a careless change could destroy them:

- PolicyCore calculates premiums correctly. Its rules hold 15 years of experience.
- Claims assessment is quick, and staff like the screens.
- Northway's agreed-value product is respected in its market.
- BillingHub is stable and cheap.

## Facts, with their sources

| Fact | Source | Confidence |
|---|---|---|
| 31 connections, two without an owner | Network logs, interviews | High |
| 34 small applications beyond the main seven | Survey, access logs | Medium |
| 48 of 212 renewal rules no longer apply | Rule sample against live policies | High |
| Two people understand the customer code | Version history, interviews | High |
| PolicyCore is unavailable during nightly processing | Operations log | High |
| Quality of Northway addresses | Unknown until the trial in WP2 | **Low** |

The last row shows something we do *not* know. It is the greatest risk in the programme, so it is tested first.

## If nothing changes

| Year | Likely effect |
|---|---|
| 1 | Special support becomes necessary for old software |
| 2 | One of the two experts may leave. Changes slow down further |
| 3 | Competitors launch several products for each one of ours |
| Any | A security problem that cannot be corrected |

Estimated extra cost: about 1.0 million euros more each year, before any major incident.
