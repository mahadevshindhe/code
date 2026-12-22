# API Gateway and BFF

> Status: DONE. Notes only, no runnable code.

## 1. Concept

An **API gateway** is the single entry point between external clients and internal services. It routes requests and handles concerns every API needs, such as TLS, authentication and rate limiting.

A **Backend for Frontend (BFF)** is a backend built for **one type of client**. It calls several services and returns exactly what that client's screens need.

```mermaid
flowchart LR
    W["Web app"] --> GW
    M["Mobile app"] --> GW
    P["Partner systems"] --> GW
    GW["API gateway<br/>TLS, auth, rate limits, routing"]
    GW --> WB["Web BFF"]
    GW --> MB["Mobile BFF"]
    GW -->|"public API"| O
    WB --> O["Order service"]
    WB --> C["Catalog service"]
    WB --> R["Review service"]
    MB --> O
    MB --> C
```

| | API gateway | BFF |
|---|---|---|
| Scope | All clients, all APIs | One client type |
| Contains | Generic, cross-cutting policy | Aggregation and shaping for screens |
| Owned by | Platform team | The frontend team |
| Changes when | Policy or routing changes | A screen changes |
| Typical number | One (or one per domain or region) | One per client experience |
| Business rules? | No | No, only presentation logic |

They work together: the gateway asks "is this request allowed, and where does it go?", while the BFF asks "what does this screen need?".

A gateway is a specialised [reverse proxy](../../03-load-balancing-and-proxies/reverse-proxy) that understands APIs and client identity.

## 2. Why It Matters for an Architect

- **It decouples clients from topology.** Services can be split, merged or moved without shipping a new mobile app. This also makes [strangler fig migration](../strangler-fig-migration) possible.
- **It enforces policy in one place.** TLS, token validation, quotas and access logs are consistent.
- **It is on every request's path.** Its availability caps the availability of the whole platform, and its latency is added to every call.
- **It attracts logic.** Without discipline it turns into a shared bottleneck that every team must queue up to change.
- **It is not the security perimeter.** Services still need to authorise requests themselves (see [Zero Trust](../../11-security/zero-trust)).

## 3. Scenario: The Request Pipeline

```mermaid
flowchart TB
    REQ([Request]) --> TLS["Terminate TLS"]
    TLS --> CLEAN["Strip untrusted<br/>identity headers"]
    CLEAN --> AUTH["Authenticate<br/>validate JWT"]
    AUTH --> RL["Rate limit<br/>per client"]
    RL --> ROUTE["Match route"]
    ROUTE --> RES["Timeout +<br/>circuit breaker"]
    RES --> UP["Upstream service"]
    AUTH -->|"invalid"| E1["401"]
    RL -->|"over limit"| E2["429"]
    ROUTE -->|"no match"| E3["404"]
    RES -->|"open / timed out"| E4["503 / 504"]
```

Order matters. Reject cheaply first, and rate-limit by identity only after that identity is verified. Add a coarse per-IP limit *before* authentication as well, so that floods of invalid tokens do not consume CPU.

### What belongs where

| Concern | Gateway | BFF | Service |
|---|---|---|---|
| TLS termination, WAF | ✔ | | |
| Authentication (who are you?) | ✔ validates token | Holds web session | Validates token again |
| Coarse authorisation ("has scope `orders:read`") | ✔ | | ✔ |
| Fine authorisation ("owns this order") | | | ✔ only here |
| Rate limiting | ✔ per client | | Per expensive operation |
| Combining several services | | ✔ | |
| Shaping data for a screen | | ✔ | |
| Business rules | | | ✔ only here |
| Correlation / trace ID | ✔ starts it | Propagates | Propagates |

## 4. Scenario: Aggregation for a Mobile Screen

Without a BFF, a phone on a slow network makes many round trips and downloads fields it never displays.

```mermaid
sequenceDiagram
    participant App as Mobile app
    participant BFF as Mobile BFF
    participant O as Order service
    participant C as Catalog service
    participant S as Shipping service
    App->>BFF: GET /home/orders/42
    BFF->>O: GET /orders/42
    O-->>BFF: order with product IDs
    par fetch in parallel
        BFF->>C: GET /products?ids=7,9
        C-->>BFF: names, thumbnails
    and
        BFF->>S: GET /shipments?order=42
        S--xBFF: timeout after 300 ms
    end
    BFF-->>App: 200 order + products, tracking = unavailable
```

Three rules for aggregation:

1. **Call in parallel** when calls are independent. Latency becomes the slowest call instead of the sum.
2. **Decide which parts are required.** Without the order there is no screen (return an error). Without tracking there is still a useful screen (return a partial response).
3. **Use a time budget.** If the client waits 1 s, downstream calls get, say, 300 ms each. See [Retry, Timeout and Bulkhead](../retry-timeout-bulkhead).

Use batch endpoints (`?ids=7,9`) rather than one call per product, or the N+1 problem simply moves into the data centre.

## 5. Scenario: BFF and Browser Security

For browser apps, tokens in JavaScript-accessible storage can be stolen through XSS. A BFF can keep them on the server:

```mermaid
sequenceDiagram
    participant B as Browser
    participant BFF as Web BFF
    participant IdP as Identity provider
    participant API as Order service
    B->>BFF: GET /login
    BFF-->>B: redirect to IdP
    B->>IdP: sign in
    IdP-->>B: redirect with code
    B->>BFF: callback with code
    BFF->>IdP: exchange code for tokens
    IdP-->>BFF: access + refresh token
    BFF-->>B: session cookie (HttpOnly, Secure, SameSite)
    B->>BFF: GET /orders with cookie
    BFF->>API: GET /orders with Bearer token
    API-->>B: orders, via BFF
```

The browser holds only an opaque session cookie. In exchange, the BFF needs CSRF protection and a session store shared by all its instances. More in [OAuth2 / OIDC / JWT](../../11-security/oauth2-oidc-jwt).

## 6. Scenario: Choosing a Topology

```mermaid
flowchart TB
    Q1{"How many client types<br/>with different needs?"}
    Q1 -->|"one"| G["Gateway only"]
    Q1 -->|"several"| Q2{"Do separate teams own<br/>those clients?"}
    Q2 -->|"yes"| B["Gateway + BFF per client"]
    Q2 -->|"no"| Q3{"Are the data shapes<br/>very different?"}
    Q3 -->|"yes"| GQL["One GraphQL layer<br/>or a few BFFs"]
    Q3 -->|"no"| G
```

| Option | Good fit | Watch out for |
|---|---|---|
| Gateway only | One client, or a public API | Aggregation creeping into the gateway |
| BFF per client | Different web, mobile and TV experiences | Duplicate code across BFFs |
| [GraphQL](../../02-networking-and-apis/graphql) layer | Many screens with varied data needs | Query cost control, N+1, caching |
| Managed gateway (AWS API Gateway, Apigee, Azure APIM) | Public APIs, developer portal, usage plans | Cost per call, vendor limits |
| Kubernetes Gateway API implementation | Platform-managed routing | Less room for custom code |

**Gateway vs service mesh:** a gateway handles **north-south** traffic (into the system). A [mesh](../service-mesh) handles **east-west** traffic (between services). Many systems use both.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Gateway vs direct client access | Stable entry point, central policy; extra hop and critical component | Fewer parts; clients coupled to topology |
| One BFF per client vs shared | Each team moves alone; some duplication | Less code; becomes a compromise for everyone |
| Validate tokens at gateway only vs also in services | Simple; anything inside the network is trusted | Defence in depth; small CPU cost |
| Partial response vs fail everything | Better experience; clients must handle gaps | Simple contract; one weak service breaks the page |
| Self-hosted vs managed | Full control, own operations | Fast start, per-request cost |
| Reactive vs servlet gateway | High concurrency with few threads; harder debugging | Familiar model; virtual threads narrow the gap |

## 8. Anti-patterns

- **Smart gateway:** business rules or orchestration in filters. It becomes a new ESB.
- **One shared gateway deployable that all teams edit:** a release bottleneck. Let teams own their route configuration.
- **BFF with its own business database:** it has become a service. Session and cache data are fine.
- **Trusting client-supplied headers:** if the gateway does not strip an incoming `X-User-Id`, anyone can impersonate anyone.
- **Services reachable around the gateway:** use network policies or mTLS so the gateway cannot be bypassed.
- **Retrying non-idempotent requests at the edge:** duplicate orders.
- **Single gateway instance:** a single point of failure for the whole platform.
- **Unbounded aggregation:** a BFF call that fans out to 30 services inherits the worst latency of all of them.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Gateway on Netty / WebFlux | `spring-cloud-starter-gateway-server-webflux` |
| Gateway on servlet stack | `spring-cloud-starter-gateway-server-webmvc` |
| BFF calls | `RestClient`, HTTP interface clients, virtual threads |
| Login and token relay | Spring Security OAuth2 Client, `TokenRelay` filter |
| Shared rate limits | `RequestRateLimiter` filter with Redis |
| Circuit breaking | `CircuitBreaker` filter with Resilience4j |

```yaml
# Spring Cloud Gateway 5.x, WebFlux server. Older versions use the prefix spring.cloud.gateway.
spring:
  cloud:
    gateway:
      server:
        webflux:
          httpclient:
            connect-timeout: 1000      # milliseconds
            response-timeout: 3s
          default-filters:
            - RemoveRequestHeader=X-User-Id    # never trust identity sent by clients
          routes:
            - id: orders
              uri: http://order-service:8080
              predicates:
                - Path=/api/orders/**
              filters:
                - StripPrefix=1
                - name: RequestRateLimiter
                  args:
                    key-resolver: "#{@clientKeyResolver}"
                    redis-rate-limiter.replenishRate: 50
                    redis-rate-limiter.burstCapacity: 100
                - name: CircuitBreaker
                  args:
                    name: orders
                    fallbackUri: forward:/fallback/orders
```

```java
// BFF aggregation: the order is required, tracking is optional.
OrderScreen load(UUID id) {
    Order order = orders.get(id);                       // failure here fails the request
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
        var products = pool.submit(() -> catalog.byIds(order.productIds()));
        var tracking = pool.submit(() -> trackingOrUnavailable(id));  // catches its own errors
        return OrderScreen.of(order, products.get(), tracking.get());
    } catch (ExecutionException | InterruptedException e) {
        throw new UpstreamException(e);
    }
}
// The HTTP clients need their own timeouts: closing the executor waits for running tasks.
```

## 10. Design Checklist

- [ ] No business rules in the gateway or BFF
- [ ] At least two gateway instances across zones, load tested to peak
- [ ] Untrusted identity and forwarding headers stripped at the edge
- [ ] Services validate tokens and do their own fine-grained authorisation
- [ ] Services cannot be reached except through the gateway or mesh
- [ ] Every route has a timeout; retries only for idempotent requests
- [ ] BFF calls run in parallel, with required and optional parts defined
- [ ] Each BFF is owned by the team that owns its client
- [ ] Trace ID created or continued at the edge
- [ ] Per-route dashboards: rate, errors, p99, gateway overhead

---

## 11. Interview Questions

1. **What does an API gateway do?**
   It provides a single entry point that routes requests and applies cross-cutting policy such as TLS, authentication, rate limiting and logging.

2. **Gateway vs load balancer?**
   A load balancer spreads traffic over instances of a service. A gateway chooses *which* service and applies API-level policy, and often sits behind a load balancer itself.

3. **Gateway vs BFF?**
   The gateway is generic and serves every client. A BFF is specific to one client, aggregates data for its screens and is owned by that client's team.

4. **Is the gateway a single point of failure?**
   It is logically central but should be physically redundant: stateless instances in several zones behind a load balancer, with shared state such as rate counters in Redis.

5. **Should services still authenticate if the gateway does?**
   Yes. The gateway can be bypassed or misconfigured, and only the service knows whether the caller owns a resource.

6. **How do you stop a gateway becoming a monolith?**
   Allow only cross-cutting policy, put aggregation in BFFs, let teams own their routes, and keep business rules in services.

7. **How should a BFF handle one failing dependency?**
   Classify each dependency as required or optional. Fail for required ones; return a partial response with a clear marker for optional ones.

8. **Why does a BFF help browser security?**
   It keeps OAuth tokens on the server and gives the browser only an HttpOnly session cookie, so XSS cannot read the tokens.

---

## 12. References

- Chris Richardson, *API Gateway / Backends for Frontends* (microservices.io)
- Sam Newman, *Backends For Frontends* (samnewman.io, 2015)
- Phil Calçado, *The Back-end for Front-end Pattern (BFF)* (2015)
- Spring Cloud Gateway reference documentation (docs.spring.io)
- IETF, *OAuth 2.0 for Browser-Based Applications*
- Kubernetes *Gateway API* (gateway-api.sigs.k8s.io)
