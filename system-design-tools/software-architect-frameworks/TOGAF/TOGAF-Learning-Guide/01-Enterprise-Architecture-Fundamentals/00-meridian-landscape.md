# The Meridian Landscape

[Module index](README.md)

Meridian Insurance is fictional. All its names, figures and events are invented for teaching.

## The business

Meridian sells motor, home and small-business insurance through brokers, a call centre and a website. It grew by acquiring a motor specialist, **Northway**, which still runs its own systems.

The board has set three goals:

| ID | Goal | Measure |
|---|---|---|
| G1 | Launch products faster | New product live in 6 weeks, from 9 months today |
| G2 | Give customers one view of their policies | 80% of service requests completed online |
| G3 | Reduce operational risk | No critical system on unsupported software |

## The application landscape

| Application | Purpose | Technology | Owner | Main issue |
|---|---|---|---|---|
| **PolicyCore** | Quotes, policies, renewals | Java 8 monolith on a traditional application server, Oracle | Policy Operations | Every product change needs a full release |
| **ClaimsDesk** | Claims handling | Java 8 web application, same Oracle database | Claims | Reads PolicyCore tables directly |
| **Northway Motor** | Motor policies and claims | .NET, SQL Server | Northway unit | Duplicates PolicyCore and ClaimsDesk functions |
| **BillingHub** | Premium collection | Vendor package | Finance | Nightly file exchange only |
| **BrokerPortal** | Broker quotes | Spring Boot 2 | Sales | Calls PolicyCore through a private API |
| **CustomerWeb** | Customer self-service | Java 8, server-side pages | Marketing | Cannot show Northway policies |
| **ReportMart** | Regulatory and management reports | Oracle, scheduled jobs | Finance | Conflicting customer counts |

```mermaid
flowchart LR
    BP["BrokerPortal"] -->|private API| PC["PolicyCore"]
    CW["CustomerWeb"] -->|direct SQL| DB[("Shared Oracle<br/>database")]
    PC --> DB
    CD["ClaimsDesk"] -->|direct SQL| DB
    PC -->|nightly file| BH["BillingHub"]
    DB -->|batch extract| RM["ReportMart"]
    NW["Northway Motor"] --> NDB[("SQL Server")]
    NDB -->|monthly extract| RM
```

## What a Solution Architect sees, and what an Enterprise Architect sees

A Solution Architect may see an old monolith that needs splitting. The enterprise view finds different problems:

- **Duplicated capability.** Two systems manage motor policies.
- **No owner for customer data.** Four applications hold customer records, and none is authoritative.
- **Hidden coupling.** The shared database is the real integration layer, so no application can change safely alone.
- **Goals blocked by structure.** G2 cannot be met by rebuilding CustomerWeb, because the Northway data is not reachable.

Splitting PolicyCore into services would fix none of these by itself.
