# Architecture Diagrams

All diagrams are Mermaid. GitHub renders them inline; in IntelliJ or VS Code, enable a Mermaid preview plugin. Each diagram is followed by an explanation of its components.

1. [Neo4j internal architecture](#1-neo4j-internal-architecture-overview)
2. [Spring Boot and Neo4j integration](#2-spring-boot-and-neo4j-integration)
3. [Docker-based local environment](#3-docker-based-local-environment)
4. [Request flow from REST API to Neo4j](#4-request-flow-from-rest-api-to-neo4j)
5. [Graph data model](#5-graph-data-model)
6. [Fraud detection architecture](#6-fraud-detection-architecture)
7. [Recommendation engine](#7-recommendation-engine)
8. [Enterprise Neo4j deployment](#8-enterprise-neo4j-deployment)

---

## 1. Neo4j internal architecture overview

```mermaid
graph TB
    subgraph Clients
        J[Java Driver / SDN]
        B[Neo4j Browser]
        CS[cypher-shell]
    end
    J & B & CS -- "Bolt (binary, TCP 7687)<br/>or HTTP 7474" --> CON[Connectors]
    CON --> AUTH[Auth & Security]
    AUTH --> TX[Transaction manager<br/>ACID, locks, deadlock detection]
    TX --> CY[Cypher engine]
    subgraph CY [Cypher engine]
        P[Parser] --> SEM[Semantic analysis] --> PL[Cost-based planner<br/>uses statistics + indexes] --> QC[Query plan cache]
        QC --> RT[Runtime<br/>slotted / pipelined*]
    end
    RT --> KER[Kernel API]
    KER --> IDX[Index providers<br/>range, text, point,<br/>full-text Lucene, vector]
    KER --> PC[Page cache<br/>off-heap, memory-mapped pages]
    PC --> ST[Record store<br/>block format* / aligned format]
    TX --> WAL[Transaction log<br/>write-ahead log]
    ST --- DISK[(Disk: /data)]
    WAL --- DISK
```

| Component | Role |
|---|---|
| Connectors | Bolt for drivers (binary, multiplexed, with routing); HTTP for Browser and REST |
| Transaction manager | Every statement runs in a transaction. Write locks on touched entities until commit, read-committed isolation |
| Cypher engine | Parses Cypher, plans it cost-based (cardinality estimates from statistics), and caches the plan by query text, so parameters give plan reuse |
| Runtime | Executes the plan. Community: *slotted*. Enterprise adds *pipelined* and *parallel* runtimes (*) |
| Page cache | Off-heap memory that holds store pages. **The most important memory setting**: if the graph fits, reads never touch disk |
| Record store | Fixed-size records for nodes, relationships and properties. Relationship records form linked chains per node, which is **index-free adjacency** |
| Transaction log | Write-ahead log. Commits are durable once logged; the store is updated at checkpoints. Used for recovery and cluster replication |

(*) The block format and the pipelined/parallel runtimes are Enterprise features. Community uses the aligned record format and the slotted runtime.

## 2. Spring Boot and Neo4j integration

```mermaid
graph TB
    subgraph App [Spring Boot application]
        C[RestController] --> S[Service<br/>@Transactional]
        S --> R[Neo4jRepository<br/>derived + @Query]
        S --> NC[Neo4jClient<br/>any Cypher]
        R --> T[Neo4jTemplate]
        T --> NC
        S -. "begin/commit" .-> TM[Neo4jTransactionManager]
        NC --> DRV[Neo4j Java Driver<br/>connection pool]
        TM --> DRV
        MC[Neo4jMappingContext<br/>@Node, @Relationship] -.-> T
    end
    DRV -- "Bolt 7687" --> DB[(Neo4j)]
    CFG[application.yml<br/>spring.neo4j.*] -.-> DRV
```

Spring Boot auto-configuration builds a single **Driver**, which owns the connection pool. Every abstraction above it reuses the same Spring-managed transaction. Repositories map entities; `Neo4jClient` runs arbitrary Cypher in the same transaction.

## 3. Docker-based local environment

```mermaid
graph LR
    subgraph Windows [Windows host]
        DEV[Developer]
        IDE[IDE / mvn spring-boot:run<br/>:8080]
        BR[Browser<br/>localhost:7474]
        PM[Postman]
        subgraph DD [Docker Desktop / WSL 2]
            subgraph C [container: neo4j-learning]
                N[Neo4j 5.26 Community]
            end
            V1[(volume neo4j-data<br/>/data)]
            V2[(volume neo4j-logs<br/>/logs)]
            TC[Testcontainers Neo4j<br/>random ports, during mvn verify]
        end
        ENV[.env<br/>NEO4J_PASSWORD]
        REPO[repo folders<br/>scripts/ labs/ use-cases/ import/]
    end
    DEV --> IDE & BR & PM
    PM -- ":8080" --> IDE
    IDE -- "bolt://localhost:7687" --> N
    BR -- "http :7474 + bolt :7687" --> N
    N --- V1 & V2
    REPO -- "bind mounts" --> C
    ENV -. "compose + spring.config.import" .-> C & IDE
```

The two named volumes survive `docker compose down`; `down -v` deletes them. The repository folders are bind-mounted, so `cypher-shell -f /labs/...` runs the files from your checkout. Integration tests start their **own** throwaway Neo4j through Testcontainers and never touch your dev data.

## 4. Request flow from REST API to Neo4j

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant MVC as DispatcherServlet + Jackson + Validation
    participant Ctl as CustomerController
    participant Svc as CustomerService (@Transactional)
    participant Repo as CustomerRepository (SDN proxy)
    participant Drv as Driver pool
    participant Neo as Neo4j
    Client->>MVC: PUT /api/customers/c1 {json}
    MVC->>MVC: deserialize + @Valid (400 on error)
    MVC->>Ctl: update("c1", request)
    Ctl->>Svc: update(...)
    Svc->>Drv: acquire connection, BEGIN
    Svc->>Repo: findById("c1")
    Repo->>Neo: MATCH (c:Customer {id}) ... RETURN c + LIVES_AT
    Neo-->>Repo: record, mapped to Customer
    Svc->>Svc: mutate entity
    Svc->>Repo: save(customer)
    Repo->>Neo: MATCH ... WHERE c.version = $v SET ..., version + 1
    Neo-->>Repo: ok (or 0 rows, giving OptimisticLockingFailure)
    Svc->>Drv: COMMIT, release connection
    Ctl-->>Client: 200 CustomerResponse (DTO)
    Note over MVC,Ctl: GlobalExceptionHandler maps exceptions to RFC 9457 problem details (404, 409, 400)
```

## 5. Graph data model

```mermaid
graph LR
    C((Customer<br/>id, name, email, version)) -- LIVES_AT --> A((Address<br/>street, city, country))
    C -- FRIEND_OF --- C2((Customer))
    C -- PLACED --> O((Order<br/>id, orderedAt))
    O -- "CONTAINS<br/>{quantity}" --> P((Product<br/>id, sku, name, price))
    P -- BELONGS_TO --> CAT((Category<br/>name))
```

Constraints: unique `Customer.id`, `Customer.email`, `Product.id`, `Product.sku`, `Category.name`, `Order.id` and `Address.id`. Indexes: `Customer.name` (range), `product_search` (full-text). See `scripts/01-schema.cypher`.

## 6. Fraud detection architecture

```mermaid
graph LR
    subgraph Ingest
        KYC[Onboarding / KYC events]
        PAY[Payment events]
    end
    KYC & PAY --> KAFKA[(Kafka)]
    KAFKA --> SYNC[Graph sync service<br/>batch UNWIND + MERGE]
    SYNC --> PRIMARY[(Neo4j primary)]
    PRIMARY -- replication --> SEC[(Neo4j secondary<br/>analytics)]
    DEC[Real-time decision service] -- "2-3 hop check<br/>from indexed identifier" --> PRIMARY
    GDS[GDS batch: WCC, PageRank,<br/>node similarity] --> SEC
    GDS -- "write back risk scores" --> PRIMARY
    INV[Investigator UI] --> SEC
```

The real-time path does short bounded traversals on the primary (or a read replica). Heavy whole-graph algorithms run on a secondary, so OLTP latency stays stable. Detected scores are written back as properties for real-time use.

## 7. Recommendation engine

```mermaid
graph LR
    SHOP[Web shop] -- "GET /customers/{id}/recommendations" --> API[Customer Graph Service]
    API -- "read tx, routed to follower" --> N[(Neo4j)]
    ORD[Order service] -- OrderPlaced --> K[(Kafka)] --> CON[Graph consumer] -- "MERGE order subgraph" --> N
    JOB[Nightly job] -- "precompute BOUGHT_WITH / similarity" --> N
    API -. optional .-> CACHE[(Redis top-N cache)]
    subgraph Query [Real-time query]
        Q1["customer → bought products"] --> Q2["→ peers who bought them"] --> Q3["→ their other products"] --> Q4["score = #peers, filter owned"]
    end
```

## 8. Enterprise Neo4j deployment

```mermaid
graph TB
    subgraph Apps
        A1[Service A pods]
        A2[Service B pods]
    end
    A1 & A2 -- "neo4j:// routing driver<br/>writes→leader, reads→followers/secondaries" --> LB[Routing table]
    subgraph Cluster [Neo4j Enterprise cluster - one region, 3 AZs]
        P1[(Primary 1<br/>leader for db)]
        P2[(Primary 2)]
        P3[(Primary 3)]
        S1[(Secondary<br/>read scale / analytics)]
        P1 <-- "Raft consensus" --> P2
        P2 <-- "Raft" --> P3
        P1 <-- "Raft" --> P3
        P1 -- "async replication" --> S1
    end
    LB --> P1 & P2 & P3 & S1
    BK[Online backup<br/>neo4j-admin database backup] --> S1
    BK --> OBJ[(Object storage<br/>S3 / Blob)]
    MON[Prometheus + Grafana<br/>metrics endpoint] -.-> P1 & P2 & P3 & S1
    DR[(DR region:<br/>restore from backup or<br/>standby secondary)] -. "cross-region" .- OBJ
```

**Primaries** form a Raft group: a write commits when a majority acknowledges it, so 3 primaries tolerate 1 failure. **Secondaries** replicate asynchronously and scale reads and analytics. The **routing driver** (`neo4j://`) fetches the routing table and sends `@Transactional(readOnly = true)` work to readers. Clustering, online backup and Prometheus metrics are **Enterprise** features. On Community you run a single instance with offline dumps ([docs/13](../../docs/13-scaling-and-deployment.md)).
