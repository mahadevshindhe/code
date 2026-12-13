# Use Case: Recommendation Engine

## Business problem

Recommend products a customer is likely to buy, in real time, explainably, from data the business already has: purchases, browsing, and social ties. Matrix-factorisation models are powerful, but they are batch-trained and opaque. Graph-based recommendations are **computed at query time on fresh data** and are **explainable** ("customers who bought X also bought Y").

## Graph model

This use case uses the CRM model of the Spring Boot service:

```mermaid
graph LR
    C((Customer)) -- PLACED --> O((Order))
    O -- "CONTAINS {quantity}" --> P((Product))
    P -- BELONGS_TO --> CAT((Category))
    C -- FRIEND_OF --- C2((Customer))
    P -. "BOUGHT_WITH {count}<br/>(precomputed)" .- P2((Product))
```

## Architecture

```mermaid
graph LR
    WEB[Web shop] -- "GET /recommendations" --> API[Customer Graph Service<br/>Spring Boot]
    API -- "Bolt, read tx" --> N[(Neo4j)]
    ORD[Order service] -- "OrderPlaced event" --> K[(Kafka)] --> SYNC[Graph sync consumer<br/>MERGE order subgraph] --> N
    BATCH[Nightly job] -- "BOUGHT_WITH / similarity" --> N
    API -. "cache top-N per customer<br/>(optional)" .-> R[(Redis)]
```

Three strategies, combined in practice:

| Strategy | Query | When |
|---|---|---|
| Collaborative filtering (item-based) | Q1: what similar buyers bought | Customers with purchase history |
| Similar customers (Jaccard) | Q2 | Segmentation, "people like you" |
| Social | Q3: what friends bought | When a social graph exists |
| Popularity / content fallback | Q4 | Cold start (no history) |
| Precomputed `BOUGHT_WITH` | Q5 | Very large graphs where live traversal is too costly |

## Sample dataset

Load `scripts/02-seed-data.cypher` (6 customers, 6 products, 6 orders). Then:

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /use-cases/recommendation-engine/queries.cypher
```

## Expected output (verified)

| Query | Result |
|---|---|
| Q1 collaborative filtering for Alice | Clean Architecture 2, Headphones 1 |
| Q2 Jaccard similarity to Alice | Bob 0.5 (2 shared), Carol 0.333 (1 shared) |
| Q3 friends' purchases for Alice | Clean Architecture 2, Headphones 1 |
| Q4 best sellers (cold start) | Clean Architecture 3, Graph Databases 3, Headphones 2 |
| Q5 bought with Graph Databases | Clean Architecture 2, Laptop 1 |

## Spring Boot implementation

- `CustomerGraphService.recommendations()` runs Q1 and serves `GET /api/customers/{id}/recommendations?limit=5`.
- `ProductService.related()` serves "frequently bought together" at `GET /api/products/{id}/related`.

```json
GET /api/customers/c1/recommendations
[ {"productId":"p4","name":"Clean Architecture","score":2}, {"productId":"p2","name":"Headphones","score":1} ]
```

The lesson from building it is in [Lab 09](../../labs/lab-09-custom-cypher-queries/README.md#the-relationship-uniqueness-trap-a-real-bug-found-while-building-this-repo): the peer hop and the recommendation hop must be **separate `MATCH` clauses**. Otherwise relationship uniqueness silently drops peers who bought both items in one order.

## Enterprise considerations

- **Popular items dominate.** A best-seller is bought with everything. Normalise scores (Jaccard, cosine, or divide by the product's degree) or cap them.
- **Super-node customers** (resellers, test accounts) distort similarity. Exclude them by label or by degree.
- **Traversal cost** grows with orders per product. For millions of orders: precompute `BOUGHT_WITH` (Q5) or GDS node similarity nightly, and keep the real-time query 1-2 hops over precomputed edges.
- **Freshness vs cost:** live traversal reflects an order seconds after the event. Precomputed edges lag by one batch cycle.
- **Business rules:** filter out-of-stock, already-owned and age-restricted products in the same query (`WHERE NOT rec.discontinued`).
- **Evaluation:** log the recommendations you served and the clicks and purchases that followed, then A/B test the strategies. The graph makes logging *why* (the path) easy.
