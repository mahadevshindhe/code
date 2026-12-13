# Use Case: Fraud Detection

## Business problem

Fraudsters rarely act alone. Synthetic identities and fraud rings **share identifiers**: a device, a phone number, a bank account, an address. Each application looks clean in isolation. The fraud only shows when you look at how the applications connect. In SQL, "who is connected to whom, through *any* shared identifier, up to N hops" means a self-join per hop per identifier type, and the cost grows exponentially. In a graph it is a single traversal.

Typical questions:
- Which customers share a device, phone or account? (first-party fraud rings)
- How big is the connected component around a suspect?
- Is money moving in circles (round-tripping / layering)?

## Graph model

```mermaid
graph LR
    P1((Person)) -- USES --> D[Device]
    P2((Person)) -- USES --> D
    P2 -- HAS_PHONE --> PH[PhoneNumber]
    P3((Person)) -- HAS_PHONE --> PH
    P1 -- OWNS_ACCOUNT --> A[BankAccount]
    P3 -- OWNS_ACCOUNT --> A
    P1 -- "SENT {amount}" --> P2
    P2 -- "SENT {amount}" --> P3
    P3 -- "SENT {amount}" --> P1
```

Identifiers are **nodes, not properties**. That is the key modeling decision: two people sharing a phone number are then connected through one node, and a traversal finds the link. If the phone were a property, you would need a value comparison across all people.

## Architecture

```mermaid
graph LR
    subgraph Sources
        ONB[Onboarding / KYC]
        TX[Payments stream]
    end
    ONB -- "events" --> K[(Kafka)]
    TX -- "events" --> K
    K --> ING[Ingestion service<br/>Spring Boot<br/>UNWIND batch MERGE]
    ING --> N[(Neo4j)]
    API[Fraud API<br/>Spring Boot<br/>UseCaseQueryService] --> N
    API --> CASE[Case management UI]
    N -. "nightly GDS: WCC, PageRank<br/>(Enterprise / GDS)" .-> N
    RULES[Real-time decision<br/>at onboarding] --> API
```

1. **Ingestion:** events are upserted idempotently with `MERGE` on identifier keys, in batches (`UNWIND $rows`).
2. **Real-time check:** during onboarding, the decision service asks "is this device or phone already linked to a known ring?" This is a 1-3 hop traversal from an indexed identifier, returning in milliseconds.
3. **Batch analytics:** ring detection over the whole graph (connected components, centrality) runs offline. The Neo4j Graph Data Science library does this at scale. The Cypher in `queries.cypher` works on Community for modest graphs.
4. **Investigation:** analysts explore the subgraph visually, in Neo4j Bloom or Browser, or in your own UI.

## Sample dataset

[dataset.cypher](dataset.cypher): Grace and Heidi are legitimate customers. Ivan, Judy and Mallory form a ring: they share device `dev-android-77`, phone `+44-7000-000001` and account `GB00-ACC-9999`, and pass money around in a circle.

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /use-cases/fraud-detection/dataset.cypher
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /use-cases/fraud-detection/queries.cypher
```

## Cypher and expected output (verified)

**Q1, shared identifiers:**

```cypher
MATCH (p:Person)-[:USES|HAS_PHONE|OWNS_ACCOUNT]->(shared)<-[:USES|HAS_PHONE|OWNS_ACCOUNT]-(other:Person)
WHERE p.name < other.name
WITH p, other, collect(DISTINCT labels(shared)[0] + ':' + coalesce(shared.id, shared.number)) AS sharedItems
RETURN p.name AS person, other.name AS linkedTo, sharedItems, size(sharedItems) AS strength
ORDER BY strength DESC, person, linkedTo;
```

```
"Ivan", "Judy",    ["Device:dev-android-77"], 1
"Ivan", "Mallory", ["BankAccount:GB00-ACC-9999"], 1
"Judy", "Mallory", ["PhoneNumber:+44-7000-000001"], 1
```

`p.name < other.name` reports each pair once. **Q2** (the whole ring from one suspect) returns `["Ivan", "Judy", "Mallory"]`. **Q3** (circular money flow) returns `Ivan -> Judy -> Mallory -> Ivan` with 28 200 moved. **Q4** (risk score) gives Ivan, Judy and Mallory 2 links each, and Grace and Heidi 0.

## Spring Boot implementation

`UseCaseQueryService.fraudRings()` runs Q1 through `Neo4jClient`, exposed as:

```
GET /api/use-cases/fraud/rings
```

```json
[ {"person":"Ivan","linkedTo":"Judy","sharedItems":["Device:dev-android-77"],"strength":1},
  {"person":"Ivan","linkedTo":"Mallory","sharedItems":["BankAccount:GB00-ACC-9999"],"strength":1},
  {"person":"Judy","linkedTo":"Mallory","sharedItems":["PhoneNumber:+44-7000-000001"],"strength":1} ]
```

The test is `UseCaseQueryServiceIT.fraudRingLinksSharedDevicesAndAccounts`.

## Enterprise considerations

- **Super nodes:** a shared identifier like a call-centre phone number or a public Wi-Fi IP connects thousands of people and drowns the signal. Detect high-degree identifiers (`COUNT { (i)<--() } > 100`), then flag them (`:Whitelisted`) and exclude them from traversals.
- **Latency budget:** real-time checks must anchor on an *indexed* identifier and use bounded depth (2-3 hops).
- **Explainability:** return the path (`nodes(path)`), not just a score. Investigators and regulators need to see *why* a case was flagged.
- **PII:** identifiers are personal data. Hash phone and account numbers for matching when you can, restrict Browser access, and use RBAC (Enterprise) for property-level security.
- **Scale-out analytics:** use GDS algorithms (Weakly Connected Components, Louvain, PageRank) on a read replica or a separate analytics instance, so OLTP checks keep their latency.
