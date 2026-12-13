# Lab 13: REST API Integration

**Goal:** exercise every endpoint through Swagger, PowerShell and Postman, and trace each one down to its Cypher.
**Time:** 60 minutes. **Prerequisites:** the app runs (Lab 04), and seed data plus use-case datasets are loaded.

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /scripts/02-seed-data.cypher
"fraud-detection","identity-and-access-management","dependency-analysis","knowledge-graph","supply-chain" |
  ForEach-Object { docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f "/use-cases/$_/dataset.cypher" }
```

**Tools:**
- Swagger UI: <http://localhost:8080/swagger-ui.html>. The OpenAPI JSON is at `/v3/api-docs`.
- Postman: import [`postman/neo4j-learning-collection.json`](../../postman/neo4j-learning-collection.json). The `baseUrl` variable is `http://localhost:8080`. Every request has test scripts.
- PowerShell: the `Invoke-RestMethod` lines below.

All responses below were captured from a real run against the seed data.

## Request flow

```mermaid
sequenceDiagram
    participant Client
    participant Controller as CustomerController
    participant Service as CustomerGraphService
    participant Repo as CustomerRepository / Neo4jClient
    participant Driver as Neo4j Java Driver (pool)
    participant DB as Neo4j
    Client->>Controller: GET /api/customers/c1/recommendations
    Controller->>Service: recommendations("c1", 5)
    Service->>Service: @Transactional(readOnly) begins tx
    Service->>Repo: existsById("c1")
    Repo->>Driver: Bolt RUN MATCH ... (same tx)
    Service->>Repo: Neo4jClient.query(RECOMMENDATION_QUERY)
    Driver->>DB: Bolt RUN + PULL
    DB-->>Driver: records
    Driver-->>Service: List<Recommendation>
    Service-->>Controller: commit tx
    Controller-->>Client: 200 JSON
```

---

## Customer APIs

### POST /api/customers

```json
{ "name": "Zoe", "email": "zoe@example.com",
  "address": { "street": "1 High St", "city": "Leeds", "country": "UK" } }
```

Response: **201 Created**, with header `Location: http://localhost:8080/api/customers/0e9eda51-...`

```json
{ "id": "0e9eda51-ac32-4d03-8521-e66639232442", "name": "Zoe", "email": "zoe@example.com",
  "address": { "street": "1 High St", "city": "Leeds", "country": "UK" } }
```

- **Implementation:** `CustomerController.create` calls `CustomerService.create`, which calls `customers.save(new Customer(...))`.
- **Cypher:** SDN generates a `CREATE (:Customer {...})`, then `MERGE`s the `LIVES_AT` relationship to a new `(:Address)`, all in one transaction. See `labs/lab-05-crud-operations/crud-equivalents.cypher`.
- **Errors:** `400` on validation (empty name, invalid email); `409` on a duplicate email (uniqueness constraint).

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/customers -ContentType application/json `
  -Body '{"name":"Zoe","email":"zoe@example.com","address":{"street":"1 High St","city":"Leeds","country":"UK"}}'
```

### GET /api/customers/{id}

`GET /api/customers/c1` returns **200**:

```json
{ "id": "c1", "name": "Alice", "email": "alice@example.com",
  "address": { "street": "1 Baker St", "city": "London", "country": "UK" } }
```

Cypher (generated): `MATCH (c:Customer) WHERE c.id = $id` plus the mapped `LIVES_AT` subgraph. For an unknown id: **404**

```json
{ "type": "about:blank", "title": "Not Found", "status": 404, "detail": "Customer not found: x", "instance": "/api/customers/x" }
```

### GET /api/customers?page=0&size=2

Paged and sorted by name (size is 1..100):

```json
[ { "id": "c1", "name": "Alice", ... }, { "id": "c2", "name": "Bob", ... } ]
```

Cypher: `MATCH (c:Customer) RETURN c ORDER BY c.name SKIP $skip LIMIT $limit`.

### PUT /api/customers/{id}

Request: the same shape as POST. Response: **200**, the updated customer. The address node is updated in place. `@Version` guards against lost updates (a concurrent change returns 409).

### DELETE /api/customers/{id}

Returns **204**. Cypher (`CustomerRepository.deleteWithAddress`):

```cypher
MATCH (c:Customer {id: $id})
OPTIONAL MATCH (c)-[:LIVES_AT]->(a:Address)
DETACH DELETE c, a
```

Orders are kept on purpose: they are business records.

---

## Graph APIs

### GET /api/customers/{id}/friends

`/api/customers/c1/friends` returns `[ {"id":"c2","name":"Bob",...}, {"id":"c3","name":"Carol",...} ]`

```cypher
MATCH (:Customer {id: $id})-[:FRIEND_OF]-(f:Customer)
OPTIONAL MATCH (f)-[r:LIVES_AT]->(a:Address)
RETURN f, collect(r), collect(a) ORDER BY f.name
```

The pattern has no arrow, so friendships stored in either direction match.

### PUT /api/customers/{id}/friends/{friendId}

Returns **204**, and is idempotent (`MERGE (a)-[:FRIEND_OF]-(b)`). Returns 404 if either customer is missing, and 400 for self-friendship.

### GET /api/customers/{id}/network?depth=2

```json
[ {"id":"c2","name":"Bob","distance":1}, {"id":"c3","name":"Carol","distance":1}, {"id":"c4","name":"Dave","distance":2} ]
```

```cypher
MATCH (c:Customer {id: $id})
MATCH path = (c)-[:FRIEND_OF*1..2]-(other:Customer)
WHERE other <> c
RETURN other.id AS id, other.name AS name, min(length(path)) AS distance
ORDER BY distance, name
```

`depth` must be 1..4, otherwise you get 400. It is formatted into the query after validation, because a variable-length bound cannot be a parameter.

### GET /api/customers/{id}/recommendations?limit=5

```json
[ {"productId":"p4","name":"Clean Architecture","score":2}, {"productId":"p2","name":"Headphones","score":1} ]
```

```cypher
MATCH (c:Customer {id: $id})-[:PLACED]->(:Order)-[:CONTAINS]->(p:Product)
WITH c, collect(DISTINCT p) AS bought
UNWIND bought AS p
MATCH (p)<-[:CONTAINS]-(:Order)<-[:PLACED]-(peer:Customer)
WHERE peer <> c
MATCH (peer)-[:PLACED]->(:Order)-[:CONTAINS]->(rec:Product)
WHERE NOT rec IN bought
RETURN rec.id AS productId, rec.name AS name, count(DISTINCT peer) AS score
ORDER BY score DESC, name LIMIT $limit
```

This is item-based collaborative filtering. `score` is the number of distinct similar customers who bought the product. Alice bought the Laptop and Graph Databases. Bob (Laptop, Graph Databases) and Carol (Graph Databases) both bought Clean Architecture, which gives a score of 2. Only Bob bought Headphones, which gives 1.

### GET /api/customers/{id}/common-friends?otherId=c4

`/api/customers/c1/common-friends?otherId=c4` returns `[ Bob, Carol ]` (full customer objects).

```cypher
MATCH (:Customer {id: $id})-[:FRIEND_OF]-(f:Customer)-[:FRIEND_OF]-(:Customer {id: $otherId})
WITH DISTINCT f
OPTIONAL MATCH (f)-[r:LIVES_AT]->(a:Address)
RETURN f, collect(r), collect(a) ORDER BY f.name
```

---

## Product APIs

### POST /api/products

```json
{ "sku": "SKU-EREADER", "name": "E-Reader", "price": 99.0, "category": "Electronics" }
```

Returns **201**:

```json
{ "id": "635c4fd2-da83-488c-9b97-0179763bbacd", "sku": "SKU-EREADER", "name": "E-Reader", "price": 99.0, "category": "Electronics" }
```

The category is looked up by name (`CategoryRepository.findByName`) and created on first use. The unique `category_name` constraint prevents duplicates under concurrency: the second concurrent creator gets a 409 and can retry.

### GET /api/products/{id}

`/api/products/p1` returns `{ "id":"p1", "sku":"SKU-LAPTOP", "name":"Laptop", "price":1200.0, "category":"Electronics" }`

### GET /api/products/{id}/related

"Frequently bought together". `/api/products/p1/related` returns:

```json
[ {"productId":"p3","name":"Graph Databases","score":1}, {"productId":"p2","name":"Headphones","score":1} ]
```

```cypher
MATCH (p:Product {id: $id})<-[:CONTAINS]-(o:Order)-[:CONTAINS]->(other:Product)
WHERE other <> p
RETURN other.id AS productId, other.name AS name, count(DISTINCT o) AS score
ORDER BY score DESC, name LIMIT $limit
```

---

## Order API (used by the transaction lab)

### POST /api/orders

```json
{ "customerId": "c6", "items": [ { "productId": "p1", "quantity": 1 }, { "productId": "p6", "quantity": 2 } ] }
```

Returns **201**:

```json
{ "id": "93e110fd-...", "customerId": "c6", "orderedAt": "2026-12-13T05:19:03.652Z",
  "lines": [ {"productId":"p1","name":"Laptop","quantity":1,"lineTotal":1200.0},
             {"productId":"p6","name":"Yoga Mat","quantity":2,"lineTotal":60.0} ],
  "total": 1260.0 }
```

One transaction creates `(:Customer)-[:PLACED]->(:Order)-[:CONTAINS {quantity}]->(:Product)`. An unknown product returns 404, and nothing is written.

---

## Use-case APIs

| Endpoint | Verified response |
|---|---|
| `GET /api/use-cases/fraud/rings` | `Ivan-Judy [Device:dev-android-77]`, `Ivan-Mallory [BankAccount:GB00-ACC-9999]`, `Judy-Mallory [PhoneNumber:+44-7000-000001]` |
| `GET /api/use-cases/iam/users/u-carol/permissions` | `read payroll-db (payroll-admin)`, `write payroll-db (payroll-admin)`, `read wiki (employee)` |
| `GET /api/use-cases/dependencies/log4j-core/impact` | `payment-service Service 1`, `checkout-api Api 2`, `web-shop Application 3` |
| `GET /api/use-cases/knowledge/documents/doc-1/related` | `doc-2 relevance 3 [Fraud Detection, Neo4j, Graph Databases]`, `doc-3 relevance 1 [Neo4j]` |
| `GET /api/use-cases/supply-chain/suppliers/sup-chips/impact` | `Drone X1 [Rotterdam DC]`, `Smart Watch S2 [Singapore DC]` |

The Cypher for each is in `use-cases/<name>/queries.cypher` and in `UseCaseQueryService`.

## Run all of it with the Postman CLI (optional)

```powershell
npm install -g newman
newman run postman\neo4j-learning-collection.json
```

Run it against freshly seeded data: the collection creates Zoe, then deletes her, so it can be rerun.

## Checkpoint

- [ ] Every endpoint answered as documented
- [ ] You can name the Cypher behind each endpoint
