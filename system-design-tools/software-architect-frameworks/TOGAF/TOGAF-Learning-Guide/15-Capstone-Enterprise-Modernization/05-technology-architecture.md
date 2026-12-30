# 5. Technology Architecture

Previous: [Application Architecture](04-application-architecture.md) | [Capstone index](README.md) | Next: [Current-state architecture](06-current-state.md)

**ADM phase:** D. Background: [Phase D note](../03-Architecture-Development-Method/Phase-D-Technology-Architecture/README.md) and [Module 10](../11-Cloud-and-Azure-Architecture/README.md)

## Overview

```mermaid
flowchart TB
    U["Customers, brokers"] --> FD["Front Door<br/>with web firewall"]
    subgraph R1["Primary region, three zones"]
        AP["API Management"] --> K["AKS<br/>Spring Boot services"]
        AP --> AS["App Service<br/>BrokerPortal"]
        K --> PG[("PostgreSQL<br/>zone redundant")]
        K --> RE[("Redis<br/>copies only")]
        K --> EH["Event Hubs<br/>Kafka protocol"]
        KV["Key Vault"] -.-> K
        K -.-> OB["Azure Monitor"]
    end
    FD --> AP
    PG -->|"asynchronous"| R2[("Second region:<br/>replica, backups,<br/>deployment ready")]
    K -->|"private link"| OP["On-premises:<br/>BillingHub.<br/>PolicyCore until WP7"]
```

## Services: need and choice

| Need (ABB) | Choice (SBB) | Decision |
|---|---|---|
| Container hosting | Azure Kubernetes Service | ADR-004 |
| Web hosting for one application | App Service | |
| Entry and protection | Front Door with Web Application Firewall | |
| API publishing | API Management | |
| Event distribution, Kafka protocol | Event Hubs | ADR-031 |
| Task distribution | Service Bus | |
| Relational data | Azure Database for PostgreSQL | ADR-006 |
| Fast copies | Azure Managed Redis | ADR-015 |
| Secrets and keys | Key Vault | |
| People and workload identity | Microsoft Entra ID | |
| Logs, metrics, traces | Azure Monitor, Application Insights, OpenTelemetry | |
| Runtime | Java 21 at the start, Java 25 as the standard after a trial | ADR-013 |

## Service tiers

| Tier | Workloads | Availability | RTO | RPO | Design |
|---|---|---|---|---|---|
| 1 | Policy, claims intake, entry | 99.9% | 1 hour | 5 minutes | Three zones, replica in a second region |
| 2 | Customer, Product, claims assessment | 99.5% | 4 hours | 1 hour | Three zones, restore from backup |
| 3 | Reporting, internal tools | 99% | 24 hours | 24 hours | One zone, daily backup |

## Capacity

Claims intake at storm level: 200 requests per second × 0.25 seconds gives 50 requests in progress. One pod safely handles 14, so four are needed. To survive the loss of a zone, it runs **six over three zones**.

Database connections: 6 pods × a pool of 10 = 60. Automatic scaling may go to 18 pods, which means 180. The database limit must be higher than that, with a reserve for operators.

## Security

| Layer | Measure |
|---|---|
| Identity | Multi-factor for people, workload identity for services, time-limited administrators |
| Network | Private endpoints, deny by default between services |
| Data | Encryption, own keys for restricted data |
| Supply chain | Dependency and image scan, signed images, component list |
| Detection | Central security log, rehearsed response |

BillingHub cannot use modern identity. It is isolated and reached only by the Billing adapter. The exception is recorded and reviewed each year.

## Delivery pipeline

```mermaid
flowchart LR
    C["Commit"] --> T["Tests, module rules,<br/>contracts, scan"]
    T --> I["Signed<br/>image"]
    I --> S["Test<br/>environment"]
    S --> P5["Production:<br/>5% of users"]
    P5 --> H{"Healthy?"}
    H -->|"Yes"| P["25%, then 100%"]
    H -->|"No"| B["Automatic<br/>return"]
```

A return is safe only if the database change works with both versions. Therefore changes are expanded first, and old structures are removed in a later release.

## Observability

| Question | Signal |
|---|---|
| Can customers submit claims? | Success rate and duration at the gateway |
| Is cover data current? | Age of the latest event |
| Can we recover in time? | Replication delay, warning at 2 minutes |
| Where is this claim? | Trace identifier through APIs and events |

Personal data does not belong in logs. A check in the pipeline and a filter in the log library both protect against it.

## Recovery

A region failure is handled by a named decision-maker for each shift, using written criteria. The rehearsed total was 60 minutes, after decision time was reduced from 25 to 5 minutes. That only just meets the target, so the traffic change is being automated.

## Gaps

| Service | Baseline | Target | Kind |
|---|---|---|---|
| Hosting | Traditional application server | AKS, App Service | New |
| Deployment | Manual | Automated | New |
| Monitoring | Server checks | Logs, metrics, traces | Changed |
| Database | Oracle | PostgreSQL. Oracle removed in WP7 | Replaced |
| Messaging | Files | Events, with one nightly file for BillingHub | New |
| Recovery | Untested backup | Rehearsed twice a year | Changed |
