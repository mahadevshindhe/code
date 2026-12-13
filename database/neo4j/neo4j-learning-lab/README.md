# Neo4j Learning for Java Architects

A hands-on repository for experienced Java and Solution Architects learning **Neo4j**, from graph fundamentals to enterprise architecture, with **Java 21, Spring Boot 3.5 and Spring Data Neo4j**, running locally on **Windows with Docker Desktop**.

Everything here is executable and was verified on Windows 11 with Docker Desktop:

- the Spring Boot service builds, and `mvn verify` passes **13 unit/web tests and 42 integration tests** (Testcontainers);
- **every `.cypher` file** in `scripts/`, `labs/` and `use-cases/` is executed against a real Neo4j by `CypherScriptsIT`;
- the expected outputs in the docs are the real outputs, and most are asserted by tests.

## Versions

| Component | Version | Why |
|---|---|---|
| Java | 21 LTS | Records, text blocks, `List.getFirst()` |
| Spring Boot | 3.5.16 | The latest 3.x line; manages everything below |
| Spring Framework | 6.2.19 | via Boot |
| Spring Data Neo4j | 7.5.13 | via Boot |
| Neo4j Java Driver | 5.28.13 | via Boot |
| Neo4j | **5.26 LTS Community** (`neo4j:5.26-community`, verified on 5.26.35) | Long-term-support release |
| Testcontainers | 1.21.4 | via Boot |
| JUnit | 5.12.2 | via Boot |
| springdoc-openapi | 2.8.9 | Swagger UI for Boot 3.5 |
| Maven | 3.9+ | |
| Docker Desktop | 4.x with Compose v2 (verified with Engine 29.4) | |

## Repository map

```
├── README.md                   ← you are here
├── LEARNING-ROADMAP.md         ← 6-week plan with exercises and checkpoints
├── docker-compose.yml          ← Neo4j 5.26 Community, volumes, health check
├── .env.example                ← copy to .env (git-ignored) and set NEO4J_PASSWORD
├── scripts/                    ← 01-schema.cypher, 02-seed-data.cypher (the shared dataset)
├── import/                     ← CSV files for LOAD CSV (Lab 11)
├── docs/                       ← 16 topic guides (what, why, internals, Java, best practices, interview Qs)
├── labs/                       ← 13 hands-on labs, each with a README and .cypher files
├── use-cases/                  ← 7 enterprise use cases: dataset, queries, architecture, API
├── architecture/               ← Spring Boot architecture, graph vs relational, deployment, ADRs, 8 Mermaid diagrams
├── spring-boot-project/        ← Customer Relationship Graph Service (complete, tested)
└── postman/                    ← Postman collection with tests for every endpoint
```

## Quick start (Windows PowerShell)

Prerequisites: Docker Desktop running, JDK 21, Maven 3.9+, Git.

```powershell
# 1. Clone and configure
git clone https://github.com/<your-account>/neo4j-learning-for-java-architects.git
cd neo4j-learning-for-java-architects
Copy-Item .env.example .env
notepad .env                                    # set NEO4J_PASSWORD (8+ characters)

# Load .env into this PowerShell session (used by the cypher-shell commands below)
Get-Content .env | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
    $k, $v = $_ -split '=', 2; Set-Item "env:$($k.Trim())" $v.Trim() }

# 2. Start Neo4j
docker compose up -d
docker compose ps                               # wait for "(healthy)"

# 3. Verify connectivity: open http://localhost:7474 (neo4j / your password), or:
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD "RETURN 'hello graph' AS greeting;"

# 4. Initialise the schema and sample data
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /scripts/01-schema.cypher
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /scripts/02-seed-data.cypher
"fraud-detection","identity-and-access-management","dependency-analysis","knowledge-graph","supply-chain" |
  ForEach-Object { docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f "/use-cases/$_/dataset.cypher" }

# 5. Build the Spring Boot application (JDK 21)
cd spring-boot-project
mvn clean package -DskipTests

# 6. Start Spring Boot (from spring-boot-project, so ../.env is found)
mvn spring-boot:run

# 7. Test the APIs: http://localhost:8080/swagger-ui.html, or import postman/neo4j-learning-collection.json
Invoke-RestMethod http://localhost:8080/api/customers/c1/recommendations
#   productId name               score
#   --------- ----               -----
#   p4        Clean Architecture     2
#   p2        Headphones             1

# 8. Run all tests, including Testcontainers integration tests (in a second terminal; Docker must be running)
mvn verify

# 9. Inspect the graph in Neo4j Browser (http://localhost:7474)
#    MATCH p=(:Customer {id:'c1'})-[:FRIEND_OF*1..2]-() RETURN p
```

Several JDKs installed? Use 21 for the build: `$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"; $env:Path = "$env:JAVA_HOME\bin;$env:Path"`.

Stop everything: `Ctrl+C` for Spring Boot, then `docker compose down` (keeps the data) or `docker compose down -v` (**deletes** the data).

## Learning path

| Week | Focus | Docs | Labs |
|---|---|---|---|
| 1 | Graph fundamentals and Cypher | 01-05 | 01, 02 |
| 2 | Data modeling, Docker setup | 03, 06, 07 | 01, 03 |
| 3 | Spring Boot integration, CRUD | 08 | 04, 05, 08 |
| 4 | Traversal and advanced Cypher | 05, 10 | 06, 07, 09 |
| 5 | Enterprise use cases and architecture | 14, 15, architecture/ | use-cases/, 13 |
| 6 | Performance, security, testing, production | 09-13, 16 | 10, 11, 12 |

Details, exercises and checkpoints: [LEARNING-ROADMAP.md](LEARNING-ROADMAP.md).

## The sample application: Customer Relationship Graph Service

```mermaid
graph LR
    C((Customer)) -- LIVES_AT --> A((Address))
    C -- FRIEND_OF --- C2((Customer))
    C -- PLACED --> O((Order))
    O -- "CONTAINS {quantity}" --> P((Product))
    P -- BELONGS_TO --> CAT((Category))
```

| API | Purpose |
|---|---|
| `POST/GET/PUT/DELETE /api/customers[/{id}]` | CRUD with optimistic locking |
| `GET /api/customers/{id}/friends` | Direct friends |
| `PUT /api/customers/{id}/friends/{friendId}` | Idempotent friendship |
| `GET /api/customers/{id}/network?depth=2` | Friends up to N hops, with distance |
| `GET /api/customers/{id}/recommendations` | Collaborative filtering |
| `GET /api/customers/{id}/common-friends?otherId=` | Mutual friends |
| `POST /api/products`, `GET /api/products/{id}` | Products with categories |
| `GET /api/products/{id}/related` | Frequently bought together |
| `POST /api/orders`, `GET /api/orders/{id}` | Transactional order placement |
| `GET /api/use-cases/...` | Fraud, IAM, dependency impact, knowledge graph, supply chain |

The full API reference with request and response JSON, Cypher and explanations: [Lab 13](labs/lab-13-rest-api-integration/README.md).

## Labs

| Lab | Topic |
|---|---|
| [01](labs/lab-01-neo4j-docker-setup/README.md) | Neo4j with Docker Desktop on Windows, persistence, troubleshooting |
| [02](labs/lab-02-first-cypher-queries/README.md) | First Cypher queries |
| [03](labs/lab-03-graph-data-modeling/README.md) | Graph data modeling |
| [04](labs/lab-04-spring-boot-integration/README.md) | Spring Boot integration |
| [05](labs/lab-05-crud-operations/README.md) | CRUD operations |
| [06](labs/lab-06-relationships-and-traversal/README.md) | Relationships and traversal |
| [07](labs/lab-07-complex-cypher-queries/README.md) | Complex Cypher |
| [08](labs/lab-08-spring-data-neo4j-repositories/README.md) | Spring Data Neo4j repositories |
| [09](labs/lab-09-custom-cypher-queries/README.md) | Custom Cypher queries (and a real bug) |
| [10](labs/lab-10-transactions/README.md) | Transactions |
| [11](labs/lab-11-indexing-and-performance/README.md) | Indexing and performance |
| [12](labs/lab-12-testcontainers/README.md) | Testcontainers |
| [13](labs/lab-13-rest-api-integration/README.md) | REST API integration |

## Use cases

[Social network](use-cases/social-network/README.md) · [Fraud detection](use-cases/fraud-detection/README.md) · [Recommendation engine](use-cases/recommendation-engine/README.md) · [Knowledge graph](use-cases/knowledge-graph/README.md) · [Identity and access management](use-cases/identity-and-access-management/README.md) · [Supply chain](use-cases/supply-chain/README.md) · [Dependency analysis](use-cases/dependency-analysis/README.md)

## Troubleshooting

| Problem | Fix |
|---|---|
| `failed to connect to the docker API` | Start Docker Desktop |
| `required variable NEO4J_PASSWORD is missing` | `Copy-Item .env.example .env` |
| Neo4j login fails after you changed the password in `.env` | The password is applied only on first start: `docker compose down -v; docker compose up -d` (this deletes the data), or `ALTER CURRENT USER SET PASSWORD` |
| Port 7474/7687 already in use | Change `NEO4J_HTTP_PORT`/`NEO4J_BOLT_PORT` in `.env`, and `NEO4J_URI` |
| Spring Boot: `authentication failure` with a literal `${NEO4J_PASSWORD}` | Start the app from `spring-boot-project/`, or set `$env:NEO4J_PASSWORD` |
| `release version 21 not supported` | Point `JAVA_HOME` at JDK 21 |
| Integration tests are *skipped* | Docker is not running (`@Testcontainers(disabledWithoutDocker = true)`) |
| Container restarts; log full of `chown ... Read-only file system` | Don't mount `./import` read-only |

More in [Lab 01](labs/lab-01-neo4j-docker-setup/README.md#12-troubleshooting) and [Lab 04](labs/lab-04-spring-boot-integration/README.md#troubleshooting).

## Publish this repository to GitHub

```powershell
cd neo4j-learning-for-java-architects
git init -b main
git add .
git commit -m "Neo4j learning repository for Java architects"
# with the GitHub CLI:
gh repo create neo4j-learning-for-java-architects --public --source . --push
# or create an empty repo on github.com first, then:
git remote add origin https://github.com/<your-account>/neo4j-learning-for-java-architects.git
git push -u origin main
```

`.env` is git-ignored. Check with `git status` before the first commit: no real password should appear.

## Assumptions and known limits

- Neo4j **Community**: features marked *Enterprise* in the docs (clustering, RBAC, online backup, existence constraints, metrics) are explained, but cannot be run locally with this setup.
- `scripts/` and lab scripts are meant to be run against the **seed dataset**. Each file is also self-contained enough to execute on an empty database (that is how `CypherScriptsIT` validates it).
- Money is stored as `double` in the sample for readability. Production code should use integer minor units (see `Product.java`).
