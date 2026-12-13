# 15: Enterprise Architecture Patterns with Neo4j

## 1. What is it?

Reusable architecture patterns for introducing, integrating and operating Neo4j in enterprise landscapes. Each pattern comes with its trade-offs.

## 2. Why do we need it?

Few enterprises start with Neo4j. It is introduced next to existing systems, so the integration patterns (CQRS, CDC, events, APIs) decide whether it delivers value or becomes another inconsistent silo.

## 3. How does it work: the patterns

### Pattern 1: Graph as system of record

The application writes directly to Neo4j (like this repo's `POST /api/orders`).
- ✓ Simple, strongly consistent.
- ✗ Reporting needs export. All transactional requirements fall on Neo4j.
- Use for graph-native domains: IAM, network inventory, knowledge graphs.

### Pattern 2: Graph read model (CQRS + CDC)

```mermaid
graph LR
    APP[Command side<br/>Spring Boot + JPA] --> PG[(PostgreSQL)]
    PG -- "outbox / Debezium CDC" --> K[(Kafka)]
    K -- "Neo4j Kafka Connector<br/>or Spring consumer" --> N[(Neo4j)]
    Q[Query side<br/>Spring Boot + SDN] --> N
```

- ✓ No dual writes, and the graph can be rebuilt. Each store does what it is best at.
- ✗ Eventual consistency (seconds), and two stores to run.
- Implementation rules: **idempotent `MERGE`**, keyed by source ids; handle out-of-order events (version or timestamp guards: `WHERE n.updatedAt < $ts`); keep a replay capability.

### Pattern 3: Graph-powered microservice

One bounded context (recommendations, fraud scoring) owns a Neo4j database, exposes an API, and subscribes to the events it needs. The database is private to the service (database-per-service).

### Pattern 4: Enterprise knowledge graph / data fabric

A central graph links master data from many systems (customer, product, contract, asset) by **identifiers and relationships**, not full copies. It serves lineage, impact analysis, Customer 360 and GraphRAG. Governance (ownership, provenance properties) is essential.

### Pattern 5: Graph + search + vectors (GraphRAG)

A vector or full-text index finds the entry nodes. Graph traversal adds connected context. The LLM answers with citations. Neo4j holds embeddings natively (vector index), so a single store serves both.

### Pattern 6: Analytics sidecar

Transactional workload on the primaries; GDS algorithms on a secondary or a separate instance; results (scores, communities) written back as properties for real-time use.

## 4. Important concepts

- **Idempotency:** every ingestion path must be replay-safe.
- **Bounded context:** do not build one giant graph that every team writes to without ownership.
- **Consistency boundaries:** decide per query whether stale data is acceptable.

## 5. Architecture explanation: reference architecture

```mermaid
graph TB
    subgraph Sources
        ERP[ERP] & CRM[CRM] & APPDB[(App DBs)]
    end
    Sources -- CDC/events --> BUS[(Kafka)]
    BUS --> ING[Graph ingestion services<br/>idempotent MERGE, batching]
    ING --> NEO[(Neo4j cluster)]
    NEO --> API[Graph APIs<br/>Spring Boot, SDN]
    API --> GW[API gateway] --> CONS[Web / mobile / partners]
    NEO --> GDS[GDS analytics secondary]
    GDS -- scores --> NEO
    NEO -- export --> DW[(Warehouse / BI)]
    OBS[Observability: logs, metrics, traces] -.-> ING & API & NEO
```

## 6. Real-world enterprise use cases

Fraud and AML (banks), network inventory and impact analysis (telecoms), Customer 360 (retail), supply-chain risk (manufacturing), IAM entitlement analysis (every large enterprise), clinical knowledge graphs (pharma).

## 7. Comparison with RDBMS-only architectures

An RDBMS-only architecture is simpler when the graph queries are rare. The graph read model pays off once recursive queries dominate the latency budget or the code complexity.

## 8. Java and Spring Boot implementation: an idempotent ingestion consumer

```java
@Component
public class OrderEventsConsumer {

    private static final String UPSERT = """
            UNWIND $events AS e
            MERGE (c:Customer {id: e.customerId})
            MERGE (o:Order {id: e.orderId})
            ON CREATE SET o.orderedAt = datetime(e.orderedAt)
            MERGE (c)-[:PLACED]->(o)
            WITH o, e
            UNWIND e.lines AS l
            MERGE (p:Product {id: l.productId})
            MERGE (o)-[r:CONTAINS]->(p)
            SET r.quantity = l.quantity
            """;

    private final Neo4jClient neo4jClient;

    public OrderEventsConsumer(Neo4jClient neo4jClient) { this.neo4jClient = neo4jClient; }

    // e.g. @KafkaListener(topics = "orders", batch = "true")
    @Transactional
    public void onBatch(List<Map<String, Object>> events) {
        neo4jClient.query(UPSERT).bind(events).to("events").run();   // replay-safe: MERGE everywhere
    }
}
```

## 9. Best practices: the production readiness checklist

| Area | Checklist |
|---|---|
| Fit | ADR with the top 3 graph queries and the measured gain over the current store |
| Modeling | Model reviewed against the queries; super nodes identified; constraints defined |
| Consistency | Source of truth defined; ingestion idempotent; staleness SLO documented |
| Transactions | Boundaries = use cases; batch sizes defined; retry policy for transient errors |
| Performance | PROFILE baselines for critical queries; bounded traversals; page cache ≥ store size |
| Pooling | Pool sized by Little's law; acquisition timeout; lifetime < LB idle timeout |
| Security | TLS; least-privilege service user (Enterprise); no secrets in git; parameterised Cypher only |
| Backup/DR | RPO/RTO agreed; backups automated, off-site, restore-tested; rebuild path documented |
| Observability | Health checks; slow query log; metrics (Enterprise/Aura) or log-based alerts; app-side timings |
| Deployment | Edition chosen consciously; HA topology meets the SLA; IaC (Helm/Terraform) |
| Testing | Testcontainers ITs with the production image; Cypher files validated in CI |
| Cost | RAM-driven sizing; license/Aura tier; operations skills and on-call |

## 10. Common mistakes

- Dual writes from the application to RDBMS and Neo4j, without an outbox.
- A "big bang" migration of everything into the graph.
- One shared graph without ownership or provenance.
- Treating the graph as a cache with no rebuild path.

## Decision checklist

Use Neo4j if you can answer **yes** to at least two of these:

1. Do critical queries traverse 3+ relationships, or an unknown depth?
2. Do the relationships themselves carry the business value (paths, patterns, influence)?
3. Does the relationship structure change often (new relationship types)?
4. Do users need explanations as paths?
5. Is the data highly connected and irregular (not uniform tables)?

And **no** to these:

1. Is the workload dominated by aggregation and reporting over the whole dataset?
2. Do you need horizontal write scaling beyond one powerful server?
3. Is the data mostly independent records or documents?

## 11. When should a Solution Architect use it?

Use these patterns when introducing Neo4j into an existing landscape. Start with Pattern 2 or 3, which deliver value with low risk, and grow toward Pattern 4 as the domains connect.

## 12. Interview questions

1. How would you introduce Neo4j into an estate where PostgreSQL is the system of record?
2. How do you make graph ingestion idempotent and order-tolerant?
3. When would you make Neo4j the system of record?
4. Describe a GraphRAG architecture with Neo4j.
5. What goes into a production readiness review for a Neo4j-backed service?
