# Microservices

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Microservices architecture builds a system as a set of **small, independently deployable services**, each owning one business capability and its own data, communicating over the network. The point is **independent change**: one team can change, test, deploy and scale its service without coordinating a release with others.

```mermaid
flowchart LR
    U["Web / mobile clients"] --> GW["API gateway / BFF"]
    GW --> O["Order service"]
    GW --> C["Catalog service"]
    GW --> CU["Customer service"]
    O -->|"sync: REST/gRPC"| C
    O -.->|"async: OrderPlaced"| K{{"Kafka"}}
    K -.-> P["Payment service"]
    K -.-> N["Notification service"]
    O --> ODB[("orders DB")]
    C --> CDB[("catalog DB")]
    CU --> CUDB[("customer DB")]
    P --> PDB[("payments DB")]
```

### Defining properties

| Property | Meaning | Breaks when |
|---|---|---|
| **Independently deployable** | Release one service without releasing others | Services must be deployed in lockstep |
| **Owns its data** | Only the service touches its database | Two services share tables |
| **Organised around a business capability** | "Payments", not "database layer" | Services split by technical tier |
| **Owned by one team** | Team builds and runs it ("you build it, you run it") | Shared ownership of everything |
| **Smart endpoints, dumb pipes** | Logic in services; the network/broker just carries messages | Business rules in an ESB or gateway |
| **Decentralised** | Each service picks storage and libraries that fit | — (but paved roads keep it sane) |

"Micro" is not about lines of code. A service is the right size when one team can own it and it rarely needs to change together with another service.

## 2. Why It Matters for an Architect

- **It is an organisational pattern first.** Conway's Law: system structure mirrors communication structure. Microservices pay off when many teams would otherwise block each other on one release train.
- **It trades code complexity for operational complexity.** In-process calls become network calls that fail, are slow and need retries, timeouts, [circuit breakers](../../09-microservices-patterns/circuit-breaker-resilience4j) and [idempotency](../../07-distributed-systems/idempotency).
- **Transactions become sagas.** Data consistency across services is eventual (see [Saga Pattern](../../07-distributed-systems/saga-pattern), [Transactional Outbox](../../06-messaging-and-streaming/transactional-outbox)).
- **It needs a platform.** CI/CD per service, containers and orchestration, service discovery, centralised config, [observability](../../12-observability) and on-call per team. Without these, microservices are slower than a monolith.
- **Boundaries are hard to move.** A wrong split is expensive. Most successful systems start as a [modular monolith](../monolith-and-modular-monolith) and extract services once boundaries are proven.

## 3. Scenario: Finding Service Boundaries

```mermaid
flowchart TB
    D["Domain"] --> SD["Subdomains<br/>core / supporting / generic"]
    SD --> BC["Bounded contexts<br/>(language + model boundaries)"]
    BC --> SVC["Services<br/>one or more per context, never one service spanning contexts"]
```

| Heuristic | Ask |
|---|---|
| **Business capability** | What does the business do? (pricing, fulfilment, billing) |
| **Bounded context** ([DDD](../domain-driven-design)) | Where does a word change meaning? ("Product" in catalog vs shipping) |
| **Change together** | Which code changes in the same pull requests? Keep it together |
| **Transaction boundary** | Which data must be consistent immediately? Keep it in one service |
| **Team size** | Can one team (5–9 people) own it fully? |
| **Volatility / scaling** | Does one part change or scale far more than the rest? |

Signs of a wrong cut: a feature always needs changes in two services, chatty synchronous calls between two services, or a saga to keep two services consistent for every request.

## 4. Scenario: Communication Styles

| Style | Use for | Risk |
|---|---|---|
| **Synchronous request/response** (REST, [gRPC](../../02-networking-and-apis/grpc)) | Queries; commands needing an immediate answer | Temporal coupling: if B is down, A fails; latency adds up |
| **Asynchronous events** ([Kafka](../../06-messaging-and-streaming/kafka), [RabbitMQ](../../06-messaging-and-streaming/rabbitmq)) | Notifying others that something happened | Eventual consistency, harder debugging |
| **Asynchronous commands** (queue) | Work another service must do, later | Need replies or status tracking |

```mermaid
flowchart LR
    subgraph Chain["Synchronous chain: availability multiplies"]
        direction LR
        A1["A 99.9%"] --> B1["B 99.9%"] --> C1["C 99.9%"] --> D1["D 99.9%"]
    end
    subgraph Ev["Event-driven: A depends only on the broker"]
        direction LR
        A2[A] -.-> K2{{broker}}
        K2 -.-> B2[B]
        K2 -.-> C2[C]
        K2 -.-> D2[D]
    end
```

Four services at 99.9 % each in a synchronous chain give about 99.6 % for the request. Prefer async between services, and keep synchronous chains to one or two hops.

To answer a query that needs data from several services, either **compose** at the gateway (API composition) or keep a **local read model** fed by events ([CQRS](../event-sourcing-and-cqrs)).

## 5. Scenario: The Supporting Platform

```mermaid
flowchart TB
    subgraph Edge
        GW["API gateway<br/>auth, routing, rate limiting"]
    end
    subgraph Runtime
        SD["Service discovery<br/>K8s DNS / Eureka"]
        CFG["Central config<br/>Spring Cloud Config / ConfigMaps"]
        MESH["Service mesh (optional)<br/>mTLS, retries, traffic split"]
    end
    subgraph Ops
        OBS["Observability<br/>logs, metrics, traces"]
        CI["CI/CD per service"]
        REG["Container registry + K8s"]
    end
    GW --> Runtime
    Runtime --> Ops
```

| Concern | Pattern / module |
|---|---|
| One entry point, per-client APIs | [API Gateway and BFF](../../09-microservices-patterns/api-gateway-and-bff) |
| Finding instances | [Service Discovery](../../03-load-balancing-and-proxies/service-discovery) |
| Partial failure | [Circuit breaker](../../09-microservices-patterns/circuit-breaker-resilience4j), [retry/timeout/bulkhead](../../09-microservices-patterns/retry-timeout-bulkhead) |
| Configuration | [Centralized Configuration](../../09-microservices-patterns/centralized-configuration) |
| Following a request | [Distributed tracing](../../12-observability/distributed-tracing-opentelemetry) |
| Safe releases | [Deployment strategies](../../13-cloud-and-devops/deployment-strategies) |
| Migrating from a monolith | [Strangler fig](../../09-microservices-patterns/strangler-fig-migration) |

## 6. Scenario: Data Ownership and Queries

**Database per service** is the rule. It can be a separate schema on a shared server early on, as long as no other service reads it.

| Need | Solution |
|---|---|
| Show order with customer name | Order service keeps a local copy of customer name from `CustomerUpdated` events, or the BFF composes two calls |
| Report across all services | Stream events/CDC into a [data warehouse](../../14-search-and-storage/data-warehouse-and-lake) |
| Search across services | Index events into [Elasticsearch](../../14-search-and-storage/elasticsearch) |
| Change data in two services atomically | Saga with compensations, or merge the services |
| Publish an event when data changes | Transactional outbox or CDC (Debezium) |

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Microservices vs modular monolith | Independent deploys/scaling per team; distributed failures, platform cost | One deploy, local transactions; shared release cadence |
| Sync vs async | Simple, immediate consistency, temporal coupling | Decoupled, resilient; eventual consistency, harder tracing |
| Shared DB vs DB per service | Easy joins, hidden coupling | Autonomy; duplication and sagas |
| Smaller vs larger services | Focused, more network hops and ops | Fewer hops, less autonomy |
| Shared libraries vs duplication | Consistency, coupled upgrades | Independence, some repeated code |
| Service mesh vs libraries | Language-agnostic, infra-managed | Fewer moving parts, logic in app |

## 8. Anti-patterns

- **Distributed monolith:** services that must deploy together, share a database or call each other synchronously for every request.
- **Microservices first** for a small team and an unclear domain.
- **Nanoservices:** one service per entity or per CRUD operation; huge call graphs.
- **Shared database** used as an integration layer.
- **Chatty synchronous chains** without timeouts or circuit breakers.
- **Shared domain library** that every service must upgrade in lockstep.
- **No platform:** manual deploys, no tracing, no central logs.
- **Splitting by layer:** "UI service", "business service", "data service".

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Service framework | Spring Boot, Quarkus, Micronaut |
| Gateway | Spring Cloud Gateway |
| HTTP clients | Spring `RestClient` / HTTP interface clients, OpenFeign |
| Resilience | Resilience4j, Spring Cloud Circuit Breaker |
| Messaging | Spring for Apache Kafka, Spring Cloud Stream, Spring AMQP |
| Discovery and config | Kubernetes DNS + ConfigMaps, Spring Cloud Kubernetes, Eureka, Spring Cloud Config |
| Contracts | Spring Cloud Contract, Pact, OpenAPI |
| Observability | Micrometer, OpenTelemetry, Prometheus, Grafana |
| Packaging | Buildpacks (`spring-boot:build-image`), Jib, GraalVM native images |

```java
// A synchronous call with a timeout and circuit breaker; fall back rather than fail the whole request.
@HttpExchange("/customers")
interface CustomerClient {
    @GetExchange("/{id}")
    CustomerDto get(@PathVariable UUID id);
}

@Service
@RequiredArgsConstructor
class OrderQueryService {
    private final CustomerClient customers;
    private final OrderRepository orders;

    @CircuitBreaker(name = "customer", fallbackMethod = "withoutCustomer")
    public OrderView view(UUID orderId) {
        Order o = orders.findById(orderId).orElseThrow();
        return OrderView.of(o, customers.get(o.customerId()));
    }

    OrderView withoutCustomer(UUID orderId, Throwable t) {
        return OrderView.of(orders.findById(orderId).orElseThrow(), CustomerDto.unknown());
    }
}
```

```yaml
# Timeouts are not optional between services.
spring.http.client.connect-timeout: 1s
spring.http.client.read-timeout: 2s
resilience4j.circuitbreaker.instances.customer:
  sliding-window-size: 20
  failure-rate-threshold: 50
  wait-duration-in-open-state: 10s
```

## 10. Design Checklist

- [ ] There is a reason for microservices (team scale, independent release, scaling, tech) and it is written down
- [ ] Boundaries follow business capabilities / bounded contexts
- [ ] Each service owns its data; no shared tables
- [ ] Async events preferred between services; sync chains ≤ 2 hops
- [ ] Every remote call has a timeout, retry policy and fallback or circuit breaker
- [ ] Events published via outbox or CDC; consumers idempotent
- [ ] Each service has its own pipeline, dashboards, alerts and owning team
- [ ] Distributed tracing across all services
- [ ] API and event contracts versioned and contract-tested

---

## 11. Interview Questions

1. **What are microservices?**
   Independently deployable services, each owning a business capability and its data, communicating over the network and owned by one team.

2. **When should you not use microservices?**
   Small team, new or unclear domain, no platform for CI/CD and observability, or strong consistency needed across most data.

3. **How do you choose service boundaries?**
   Business capabilities and DDD bounded contexts; keep what changes together and must be transactionally consistent in one service.

4. **How do services share data?**
   They don't share databases. They expose APIs and publish events; consumers keep local read models or compose at a gateway.

5. **How do you keep data consistent across services?**
   Sagas with compensations, transactional outbox, idempotent consumers, and accepting eventual consistency.

6. **What is a distributed monolith?**
   Services that cannot change or deploy independently, combining microservice costs with monolith coupling.

7. **Why do synchronous chains hurt availability?**
   Availability multiplies: the request succeeds only if every service in the chain is up, and latencies add.

8. **What does the platform need before microservices?**
   Automated CI/CD, container orchestration, service discovery, central config, logging, metrics, tracing and on-call ownership.

---

## 12. References

- James Lewis, Martin Fowler, *Microservices* (martinfowler.com, 2014)
- Sam Newman, *Building Microservices* (2nd ed., 2021)
- Chris Richardson, *Microservices Patterns* (2018) and microservices.io
- Martin Fowler, *MicroservicePrerequisites* and *MicroservicePremium*
- Matthew Skelton, Manuel Pais, *Team Topologies* (2019)
- Melvin Conway, *How Do Committees Invent?* (1968)
