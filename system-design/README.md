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
- [ ] [HTTP / HTTPS / TLS](02-networking-and-apis/http-https-tls)
- [ ] [DNS](02-networking-and-apis/dns)
- [ ] [REST API Design](02-networking-and-apis/rest-api-design): resources, pagination, errors (RFC 9457)
- [ ] [gRPC](02-networking-and-apis/grpc)
- [ ] [GraphQL](02-networking-and-apis/graphql)
- [ ] [WebSockets and SSE](02-networking-and-apis/websockets-and-sse)
- [ ] [API Versioning](02-networking-and-apis/api-versioning)

### Module 03 – Load Balancing and Proxies → [`03-load-balancing-and-proxies`](03-load-balancing-and-proxies)
- [ ] [Load Balancers](03-load-balancing-and-proxies/load-balancers): L4 vs L7, algorithms, health checks
- [ ] [Reverse Proxy](03-load-balancing-and-proxies/reverse-proxy)
- [ ] [Consistent Hashing](03-load-balancing-and-proxies/consistent-hashing)
- [ ] [Service Discovery](03-load-balancing-and-proxies/service-discovery): Eureka, Consul, Kubernetes DNS

### Module 04 – Caching → [`04-caching`](04-caching)
- [ ] [Caching Strategies](04-caching/caching-strategies): cache-aside, read/write-through, write-behind
- [ ] [Cache Eviction Policies](04-caching/cache-eviction-policies): LRU, LFU, TTL
- [ ] [Distributed Cache with Redis](04-caching/distributed-cache-redis)
- [ ] [CDN](04-caching/cdn)
- [ ] [Spring Cache Abstraction](04-caching/spring-cache-abstraction): Caffeine plus Redis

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
- [ ] [Message Queues](06-messaging-and-streaming/message-queues): point-to-point vs pub/sub
- [ ] [Apache Kafka](06-messaging-and-streaming/kafka): partitions, consumer groups, retention
- [ ] [RabbitMQ](06-messaging-and-streaming/rabbitmq)
- [ ] [Event-Driven Architecture](06-messaging-and-streaming/event-driven-architecture)
- [ ] [Delivery Semantics](06-messaging-and-streaming/delivery-semantics): at-most/at-least/exactly-once
- [ ] [Transactional Outbox](06-messaging-and-streaming/transactional-outbox)

### Module 07 – Distributed Systems → [`07-distributed-systems`](07-distributed-systems)
- [ ] [Consensus (Raft)](07-distributed-systems/consensus-raft)
- [ ] [Leader Election](07-distributed-systems/leader-election)
- [ ] [Saga Pattern](07-distributed-systems/saga-pattern): choreography vs orchestration
- [ ] [Two-Phase Commit](07-distributed-systems/two-phase-commit)
- [ ] [Idempotency](07-distributed-systems/idempotency)
- [ ] [Distributed Locks](07-distributed-systems/distributed-locks): Redisson, ShedLock
- [ ] [Unique ID Generation](07-distributed-systems/unique-id-generation): UUID, Snowflake
- [ ] [Clocks and Ordering](07-distributed-systems/clocks-and-ordering): Lamport and vector clocks

### Module 08 – Architecture Styles → [`08-architecture-styles`](08-architecture-styles)
- [ ] [Monolith and Modular Monolith](08-architecture-styles/monolith-and-modular-monolith): Spring Modulith
- [ ] [Layered Architecture](08-architecture-styles/layered-architecture)
- [ ] [Hexagonal Architecture](08-architecture-styles/hexagonal-architecture)
- [ ] [Clean Architecture](08-architecture-styles/clean-architecture)
- [ ] [Microservices](08-architecture-styles/microservices)
- [ ] [Event Sourcing and CQRS](08-architecture-styles/event-sourcing-and-cqrs)
- [ ] [Serverless](08-architecture-styles/serverless)
- [ ] [Domain-Driven Design](08-architecture-styles/domain-driven-design): bounded contexts, aggregates

### Module 09 – Microservices Patterns → [`09-microservices-patterns`](09-microservices-patterns)
- [ ] [Service Decomposition](09-microservices-patterns/service-decomposition)
- [ ] [API Gateway and BFF](09-microservices-patterns/api-gateway-and-bff): Spring Cloud Gateway
- [ ] [Service Mesh](09-microservices-patterns/service-mesh): Istio, Linkerd
- [ ] [Circuit Breaker with Resilience4j](09-microservices-patterns/circuit-breaker-resilience4j)
- [ ] [Retry, Timeout and Bulkhead](09-microservices-patterns/retry-timeout-bulkhead)
- [ ] [Rate Limiting](09-microservices-patterns/rate-limiting): token bucket, sliding window
- [ ] [Centralized Configuration](09-microservices-patterns/centralized-configuration): Spring Cloud Config
- [ ] [Strangler Fig Migration](09-microservices-patterns/strangler-fig-migration)

### Module 10 – The Java Platform at Scale → [`10-java-platform-at-scale`](10-java-platform-at-scale)
- [ ] [JVM Internals and GC](10-java-platform-at-scale/jvm-internals-and-gc): G1, ZGC, heap sizing
- [ ] [Concurrency and Virtual Threads](10-java-platform-at-scale/concurrency-and-virtual-threads)
- [ ] [Reactive Programming with WebFlux](10-java-platform-at-scale/reactive-programming-webflux)
- [ ] [Spring Boot Production Readiness](10-java-platform-at-scale/spring-boot-production-readiness): Actuator, graceful shutdown
- [ ] [Performance Tuning and Profiling](10-java-platform-at-scale/performance-tuning-and-profiling): JFR, async-profiler

### Module 11 – Security → [`11-security`](11-security)
- [ ] [Authentication and Authorization](11-security/authentication-and-authorization)
- [ ] [OAuth2 / OIDC / JWT](11-security/oauth2-oidc-jwt)
- [ ] [Spring Security](11-security/spring-security)
- [ ] [Secrets Management](11-security/secrets-management): Vault, cloud KMS
- [ ] [OWASP Top 10](11-security/owasp-top-10)
- [ ] [Zero Trust](11-security/zero-trust)

### Module 12 – Observability → [`12-observability`](12-observability)
- [ ] [Structured Logging](12-observability/structured-logging)
- [ ] [Metrics with Micrometer and Prometheus](12-observability/metrics-micrometer-prometheus)
- [ ] [Distributed Tracing with OpenTelemetry](12-observability/distributed-tracing-opentelemetry)
- [ ] [SLOs, SLIs and Alerting](12-observability/slo-sli-and-alerting)

### Module 13 – Cloud and DevOps → [`13-cloud-and-devops`](13-cloud-and-devops)
- [ ] [Docker](13-cloud-and-devops/docker)
- [ ] [Kubernetes](13-cloud-and-devops/kubernetes)
- [ ] [CI/CD](13-cloud-and-devops/ci-cd)
- [ ] [Infrastructure as Code](13-cloud-and-devops/infrastructure-as-code)
- [ ] [Deployment Strategies](13-cloud-and-devops/deployment-strategies): blue-green, canary, feature flags
- [ ] [Multi-Region and Disaster Recovery](13-cloud-and-devops/multi-region-and-disaster-recovery): RPO, RTO

### Module 14 – Search and Storage → [`14-search-and-storage`](14-search-and-storage)
- [ ] [Elasticsearch](14-search-and-storage/elasticsearch)
- [ ] [Blob Storage](14-search-and-storage/blob-storage): S3, presigned URLs
- [ ] [Data Warehouse and Data Lake](14-search-and-storage/data-warehouse-and-lake)

### Module 15 – Case Studies → [`15-case-studies`](15-case-studies)
Work through each case study with the framework in Module 16: requirements → estimation → API → data model → high-level design → deep dives → bottlenecks.
- [ ] [URL Shortener](15-case-studies/url-shortener)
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
