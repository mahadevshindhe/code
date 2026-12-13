# Use Case: Dependency Analysis (IT landscape / software supply chain)

## Business problem

A CVE drops in `log4j-core`. Which services, APIs and customer-facing applications are affected, which teams must act, and in what order? Microservice landscapes are dependency graphs: apps call APIs, APIs are served by services, and services use libraries. Spreadsheets and CMDB tables cannot answer transitive questions quickly. A graph answers "what breaks if X fails" with one variable-length traversal.

## Graph model

```mermaid
graph LR
    WS[web-shop<br/>:Application] -- DEPENDS_ON --> CA[checkout-api<br/>:Api]
    WS -- DEPENDS_ON --> CTA[catalog-api<br/>:Api]
    MA[mobile-app<br/>:Application] -- DEPENDS_ON --> CTA
    CA -- DEPENDS_ON --> PS[payment-service<br/>:Service]
    CTA -- DEPENDS_ON --> CS[catalog-service<br/>:Service]
    PS -- DEPENDS_ON --> L4J[log4j-core<br/>:Library]
    PS -- DEPENDS_ON --> JD[jackson-databind<br/>:Library]
    CS -- DEPENDS_ON --> JD
```

Every node has the shared label **`:Component`** plus a type label. Queries anchor on `:Component(name)`, which is unique-constrained, regardless of type. That is multi-labelling used as a modeling tool.

## Architecture

```mermaid
graph LR
    SBOM[CI: SBOM generation<br/>CycloneDX / Maven] --> ING[Ingestion]
    K8S[Runtime: service mesh / tracing] --> ING
    CMDB[CMDB / service catalog] --> ING
    ING -- "MERGE components + DEPENDS_ON" --> N[(Neo4j)]
    SEC[Security team<br/>CVE feed] -- "impact query" --> API[Dependency API]
    API --> N
    ARCH[Architects] -- "cycles, fan-in, ownership" --> API
```

## Queries and expected output (verified)

| Query | Result |
|---|---|
| Q1 Blast radius of log4j-core | payment-service (Service, 1 hop), checkout-api (Api, 2), web-shop (Application, 3) |
| Q2 Everything web-shop needs | catalog-api, catalog-service, checkout-api, jackson-databind, log4j-core, payment-service |
| Q3 Teams to notify for jackson-databind | team-catalog, team-mobile, team-payments, team-storefront |
| Q4 Cycles | none |
| Q5 Highest fan-in | jackson-databind 6, catalog-service 3, log4j-core 3, ... |

## Spring Boot implementation

`GET /api/use-cases/dependencies/log4j-core/impact` (`UseCaseQueryService.dependencyImpact`):

```json
[ {"component":"payment-service","type":"Service","hops":1},
  {"component":"checkout-api","type":"Api","hops":2},
  {"component":"web-shop","type":"Application","hops":3} ]
```

## Enterprise considerations

- **Versions matter:** model `(:Service)-[:DEPENDS_ON]->(:LibraryVersion {version})-[:VERSION_OF]->(:Library)`, so a CVE that affects a version range matches the right nodes.
- **Runtime vs build-time edges:** keep `CALLS` (observed traffic) separate from `DEPENDS_ON` (declared). Differences between them show dead or undeclared dependencies.
- **Freshness:** ingest from CI on every build, and expire edges not seen for N days.
- **Bounded depth:** real landscapes have thousands of nodes and some cycles. Always bound `*1..k`.
- This is also how teams use graphs for **architecture governance**: layering rules ("UI must not depend on the DB directly") become pattern queries that run in CI.
