# System Design for Java Solution Architects

A hands-on learning path from system design fundamentals to designing whole systems as a Java solution architect. Each topic has its own folder for notes, diagrams and runnable Java (Spring Boot) code.

## How to Use This Repo

1. Work through the modules in order. Each one builds on the ones before it.
2. For every topic, fill in its `README.md`, which has these sections: Concept, Why It Matters for an Architect, Trade-offs, Java Implementation, Interview Questions and References.
3. Put runnable code next to the notes, for example `05-databases/sharding-and-partitioning/src/...`.
4. When a topic is done, change its `Status: TODO` line to `Status: DONE` and tick it below.

## Suggested Tech Stack

| Area | Tools |
|------|-------|
| Language | Java 21+ (records, virtual threads, pattern matching) |
| Framework | Spring Boot 3.x / 4.x, Spring Cloud |
| Data | PostgreSQL, Redis, MongoDB, Elasticsearch |
| Messaging | Apache Kafka, RabbitMQ |
| Resilience | Resilience4j |
| Observability | Micrometer, Prometheus, Grafana, OpenTelemetry |
| Infra | Docker, Docker Compose, Kubernetes, Terraform |
| Testing | JUnit 5, Testcontainers, Gatling/JMeter |

## Learning Path

### Module 01 – Fundamentals → [`01-fundamentals`](01-fundamentals)
- [x] [Scalability](01-fundamentals/scalability): vertical vs horizontal, stateless services
- [x] [Latency vs Throughput](01-fundamentals/latency-vs-throughput): percentiles (p50/p99), Little's Law
- [x] [CAP and PACELC](01-fundamentals/cap-and-pacelc)
- [x] [Consistency Models](01-fundamentals/consistency-models): strong, eventual, causal, read-your-writes
- [x] [Availability and Reliability](01-fundamentals/availability-and-reliability): nines, redundancy, SPOF
- [x] [Back-of-the-Envelope Estimation](01-fundamentals/back-of-the-envelope-estimation): QPS, storage, bandwidth

### Module 02 – Networking and APIs → [`02-networking-and-apis`](02-networking-and-apis)
- [x] [HTTP / HTTPS / TLS](02-networking-and-apis/http-https-tls)
- [x] [DNS](02-networking-and-apis/dns)
- [x] [REST API Design](02-networking-and-apis/rest-api-design): resources, pagination, errors (RFC 9457)
- [x] [gRPC](02-networking-and-apis/grpc)
- [x] [GraphQL](02-networking-and-apis/graphql)
- [x] [WebSockets and SSE](02-networking-and-apis/websockets-and-sse)
- [x] [API Versioning](02-networking-and-apis/api-versioning)

### Module 03 – Load Balancing and Proxies → [`03-load-balancing-and-proxies`](03-load-balancing-and-proxies)
- [x] [Load Balancers](03-load-balancing-and-proxies/load-balancers): L4 vs L7, algorithms, health checks
- [x] [Reverse Proxy](03-load-balancing-and-proxies/reverse-proxy)
- [x] [Consistent Hashing](03-load-balancing-and-proxies/consistent-hashing)
- [x] [Service Discovery](03-load-balancing-and-proxies/service-discovery): Eureka, Consul, Kubernetes DNS

### Module 04 – Caching → [`04-caching`](04-caching)
- [x] [Caching Strategies](04-caching/caching-strategies): cache-aside, read/write-through, write-behind
- [x] [Cache Eviction Policies](04-caching/cache-eviction-policies): LRU, LFU, TTL
- [x] [Distributed Cache with Redis](04-caching/distributed-cache-redis)
- [x] [CDN](04-caching/cdn)
- [x] [Spring Cache Abstraction](04-caching/spring-cache-abstraction): Caffeine plus Redis

### Module 05 – Databases → [`05-databases`](05-databases)
- [ ] [SQL vs NoSQL](05-databases/sql-vs-nosql)
- [ ] [Indexing](05-databases/indexing): B-tree, LSM tree, composite indexes
- [ ] [Replication](05-databases/replication): leader-follower, multi-leader, quorum
- [ ] [Sharding and Partitioning](05-databases/sharding-and-partitioning)
- [ ] [Transactions and Isolation](05-databases/transactions-and-isolation): ACID, isolation levels, MVCC
- [ ] [JPA / Hibernate Performance](05-databases/jpa-hibernate-performance): N+1, batching, connection pools
- [ ] [Schema Migrations with Flyway](05-databases/schema-migrations-flyway)
- [ ] [Polyglot Persistence](05-databases/polyglot-persistence)

### Module 06 – Messaging and Streaming → [`06-messaging-and-streaming`](06-messaging-and-streaming)
- [x] [Message Queues](06-messaging-and-streaming/message-queues): point-to-point vs pub/sub
- [x] [Apache Kafka](06-messaging-and-streaming/kafka): partitions, consumer groups, retention
- [x] [RabbitMQ](06-messaging-and-streaming/rabbitmq)
- [x] [Event-Driven Architecture](06-messaging-and-streaming/event-driven-architecture)
- [x] [Delivery Semantics](06-messaging-and-streaming/delivery-semantics): at-most/at-least/exactly-once
- [x] [Transactional Outbox](06-messaging-and-streaming/transactional-outbox)

### Module 07 – Distributed Systems → [`07-distributed-systems`](07-distributed-systems)
- [x] [Consensus (Raft)](07-distributed-systems/consensus-raft)
- [x] [Leader Election](07-distributed-systems/leader-election)
- [x] [Saga Pattern](07-distributed-systems/saga-pattern): choreography vs orchestration
- [x] [Two-Phase Commit](07-distributed-systems/two-phase-commit)
- [x] [Idempotency](07-distributed-systems/idempotency)
- [x] [Distributed Locks](07-distributed-systems/distributed-locks): Redisson, ShedLock
- [x] [Unique ID Generation](07-distributed-systems/unique-id-generation): UUID, Snowflake
- [x] [Clocks and Ordering](07-distributed-systems/clocks-and-ordering): Lamport and vector clocks

### Module 08 – Architecture Styles → [`08-architecture-styles`](08-architecture-styles)
- [x] [Monolith and Modular Monolith](08-architecture-styles/monolith-and-modular-monolith): Spring Modulith
- [x] [Layered Architecture](08-architecture-styles/layered-architecture)
- [x] [Hexagonal Architecture](08-architecture-styles/hexagonal-architecture)
- [x] [Clean Architecture](08-architecture-styles/clean-architecture)
- [x] [Microservices](08-architecture-styles/microservices)
- [x] [Event Sourcing and CQRS](08-architecture-styles/event-sourcing-and-cqrs)
- [x] [Serverless](08-architecture-styles/serverless)
- [x] [Domain-Driven Design](08-architecture-styles/domain-driven-design): bounded contexts, aggregates

### Module 09 – Microservices Patterns → [`09-microservices-patterns`](09-microservices-patterns)
- [x] [Service Decomposition](09-microservices-patterns/service-decomposition)
- [x] [API Gateway and BFF](09-microservices-patterns/api-gateway-and-bff): Spring Cloud Gateway
- [x] [Service Mesh](09-microservices-patterns/service-mesh): Istio, Linkerd
- [x] [Circuit Breaker with Resilience4j](09-microservices-patterns/circuit-breaker-resilience4j)
- [x] [Retry, Timeout and Bulkhead](09-microservices-patterns/retry-timeout-bulkhead)
- [x] [Rate Limiting](09-microservices-patterns/rate-limiting): token bucket, sliding window
- [x] [Centralized Configuration](09-microservices-patterns/centralized-configuration): Spring Cloud Config
- [x] [Strangler Fig Migration](09-microservices-patterns/strangler-fig-migration)

### Module 10 – The Java Platform at Scale → [`10-java-platform-at-scale`](10-java-platform-at-scale)
- [x] [JVM Internals and GC](10-java-platform-at-scale/jvm-internals-and-gc): G1, ZGC, heap sizing
- [x] [Concurrency and Virtual Threads](10-java-platform-at-scale/concurrency-and-virtual-threads)
- [x] [Reactive Programming with WebFlux](10-java-platform-at-scale/reactive-programming-webflux)
- [x] [Spring Boot Production Readiness](10-java-platform-at-scale/spring-boot-production-readiness): Actuator, graceful shutdown
- [x] [Performance Tuning and Profiling](10-java-platform-at-scale/performance-tuning-and-profiling): JFR, async-profiler

### Module 11 – Security → [`11-security`](11-security)
- [x] [Authentication and Authorization](11-security/authentication-and-authorization)
- [x] [OAuth2 / OIDC / JWT](11-security/oauth2-oidc-jwt)
- [x] [Spring Security](11-security/spring-security)
- [x] [Secrets Management](11-security/secrets-management): Vault, cloud KMS
- [x] [OWASP Top 10](11-security/owasp-top-10)
- [x] [Zero Trust](11-security/zero-trust)

### Module 12 – Observability → [`12-observability`](12-observability)
- [x] [Structured Logging](12-observability/structured-logging)
- [x] [Metrics with Micrometer and Prometheus](12-observability/metrics-micrometer-prometheus)
- [x] [Distributed Tracing with OpenTelemetry](12-observability/distributed-tracing-opentelemetry)
- [x] [SLOs, SLIs and Alerting](12-observability/slo-sli-and-alerting)

### Module 13 – Cloud and DevOps → [`13-cloud-and-devops`](13-cloud-and-devops)
- [x] [Docker](13-cloud-and-devops/docker)
- [x] [Kubernetes](13-cloud-and-devops/kubernetes)
- [x] [CI/CD](13-cloud-and-devops/ci-cd)
- [x] [Infrastructure as Code](13-cloud-and-devops/infrastructure-as-code)
- [x] [Deployment Strategies](13-cloud-and-devops/deployment-strategies): blue-green, canary, feature flags
- [x] [Multi-Region and Disaster Recovery](13-cloud-and-devops/multi-region-and-disaster-recovery): RPO, RTO

### Module 14 – Search and Storage → [`14-search-and-storage`](14-search-and-storage)
- [ ] [Elasticsearch](14-search-and-storage/elasticsearch)
- [ ] [Blob Storage](14-search-and-storage/blob-storage): S3, presigned URLs
- [ ] [Data Warehouse and Data Lake](14-search-and-storage/data-warehouse-and-lake)

### Module 15 – Case Studies → [`15-case-studies`](15-case-studies)
Work through each case study with the framework in Module 16: requirements → estimation → API → data model → high-level design → deep dives → bottlenecks.
- [x] [URL Shortener](15-case-studies/url-shortener): code generation, caching, click counting
- [ ] [Rate Limiter](15-case-studies/rate-limiter)
- [ ] [Notification System](15-case-studies/notification-system)
- [ ] [Chat System](15-case-studies/chat-system)
- [ ] [News Feed](15-case-studies/news-feed)
- [ ] [E-Commerce Checkout](15-case-studies/e-commerce-checkout)
- [ ] [Payment System](15-case-studies/payment-system)
- [ ] [Ride Sharing](15-case-studies/ride-sharing)
- [ ] [Video Streaming](15-case-studies/video-streaming)
- [ ] [Distributed Job Scheduler](15-case-studies/distributed-job-scheduler)

### Module 16 – Architect Practice → [`16-architect-practice`](16-architect-practice)
- [ ] [Architecture Decision Records (ADRs)](16-architect-practice/architecture-decision-records)
- [ ] [C4 Model Diagrams](16-architect-practice/c4-model-diagrams)
- [ ] [NFRs and Trade-off Analysis](16-architect-practice/nfr-and-trade-off-analysis)
- [ ] [Cost Estimation](16-architect-practice/cost-estimation)
- [ ] [Stakeholder Communication](16-architect-practice/stakeholder-communication)
- [ ] [System Design Interview Framework](16-architect-practice/system-design-interview-framework)

## Folder Structure

```
system-design/
├── README.md
├── 01-fundamentals/
├── 02-networking-and-apis/
├── 03-load-balancing-and-proxies/
├── 04-caching/
├── 05-databases/
├── 06-messaging-and-streaming/
├── 07-distributed-systems/
├── 08-architecture-styles/
├── 09-microservices-patterns/
├── 10-java-platform-at-scale/
├── 11-security/
├── 12-observability/
├── 13-cloud-and-devops/
├── 14-search-and-storage/
├── 15-case-studies/
└── 16-architect-practice/
    └── <topic>/
        ├── README.md      # notes: concept, trade-offs, interview questions
        ├── diagrams/      # add when needed
        └── src/           # Java code, added when the topic is implemented
```

## Recommended Reading

- *Designing Data-Intensive Applications*, Martin Kleppmann
- *System Design Interview*, Vols. 1 & 2, Alex Xu
- *Fundamentals of Software Architecture*, Mark Richards & Neal Ford
- *Building Microservices*, Sam Newman
- *Microservices Patterns*, Chris Richardson
- *Release It!*, Michael Nygard
