# API Gateway Introduction

## 1. What is the concept?

An API gateway is a policy enforcement point that terminates client connections, decides which backend owns a request, and applies cross-cutting policy (identity, quotas, transformation, telemetry) before forwarding it. For an architect the useful definition is organisational: it is the place where the **platform team's** rules meet the **product teams'** services.

## 2. Why is it required?

With 5 services and one web client, each service can own TLS, authentication and CORS. With 60 services and web, mobile and partner clients, that means 60 implementations of token validation, each on its own patch cycle. The gateway takes the parts that must be uniform and leaves the parts that must be domain-specific in the services.

## 3. Business problem it solves

- **Partner onboarding time**: credentials, quotas and routes become configuration rather than a project in every service.
- **Audit evidence**: one control point can show that every external call was authenticated and logged.
- **Freedom to refactor**: `/payments` can move from a monolith to a service without a client release.

## 4. Architecture and design

Separate three concerns even when one product supplies all of them:

| Plane | Responsibility | Example |
|---|---|---|
| Data plane | Handles requests; must survive control-plane loss | Netty in Spring Cloud Gateway, Nginx/OpenResty in Kong and APISIX |
| Control plane | Stores and distributes configuration | Kong Admin API, APISIX Admin API with etcd, Git plus CI for file-based config |
| Management plane | Catalogue, developer portal, analytics | Usually a commercial product or in-house portal |

The gateway should own *edge* policy only. Object-level authorisation ("may this customer see this account?") needs domain data and stays in the service.

## 5. How it works internally

1. The listener accepts the connection and terminates TLS.
2. The router evaluates predicates (host, path, method, header) in priority order and picks a route.
3. Pre-filters run: correlation ID, authentication, rate limit, header rewrite.
4. A pooled upstream connection is chosen by the load balancer and the request is proxied.
5. Post-filters run in reverse order: response headers, error mapping, metrics.

Spring Cloud Gateway does this on a small number of Netty event-loop threads, so one blocking JDBC call in a filter stalls many unrelated requests. Kong and APISIX run the same phases as Lua on Nginx workers and have the same constraint.

## 6. Real-world enterprise example

A payments company exposes `/v1/customers`, `/v1/orders` and `/v1/payments` to a mobile app and 40 merchants. The gateway validates JWTs for the app and API keys for merchants, gives each merchant its contracted quota, and adds an `X-Correlation-Id` that support staff quote when investigating a disputed payment. Payment ownership checks stay in the payment service.

## 7. Architecture diagram

```mermaid
flowchart LR
  M["Mobile app"] --> G
  W["Web app"] --> G
  P["Partner system"] --> G
  subgraph Edge
    G["API Gateway<br/>TLS, routing, authn, quotas, telemetry"]
  end
  G --> C["Customer service"]
  G --> O["Order service"]
  G --> Y["Payment service"]
  G -.->|"validates tokens from"| I["Identity provider"]
  G -.->|"counters"| R[("Redis")]
```

## 8. Advantages and disadvantages

**Advantages**

- One consistent enforcement point for edge policy
- Clients are decoupled from service topology
- Uniform telemetry for every external call

**Disadvantages**

- An extra network hop and an extra tier to operate
- A shared failure domain unless it is deployed redundantly
- Can become a delivery bottleneck if one team owns every route change

## 9. Design considerations

- Budget added latency explicitly (for example p99 under 10 ms) and measure it in CI.
- Decide who may change routes. Self-service with automated policy checks scales; tickets do not.
- Keep the gateway stateless. Counters and sessions belong in an external store.
- Prevent bypass: backends should accept traffic only from the gateway network or identity.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Business rules in filters | Gateway releases become coupled to product releases; keep domain logic in services |
| Trusting the gateway as the only security layer | Any internal foothold gets full access; services must validate tokens too |
| One gateway for all traffic classes | A partner traffic spike takes down the mobile app; isolate by gateway or by quota |

## 11. When to use and when not to use

**Good fit**

- Several client types or external consumers share a set of services
- Edge policy must be provably uniform

**Poor fit or caution**

- A single application with one frontend, where a reverse proxy is enough
- Service-to-service traffic, which suits direct calls or a mesh better

## 12. Related practical labs

- [Lab 01 – Spring Cloud Gateway](../../labs/01-spring-cloud-gateway/README.md)
- [Lab 05 – Kong Gateway OSS](../../labs/05-kong-api-gateway/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **What belongs in a gateway and what does not?**<br/>Uniform edge policy belongs there. Anything needing domain data, such as ownership checks or orchestration with business rules, does not.
2. **Your gateway adds 40 ms at p99. Where do you look?**<br/>Connection reuse to upstreams, remote token introspection, synchronous Redis calls, body buffering, then blocking code on event loops.
3. **How do you stop teams from bypassing the gateway?**<br/>Network policy or mTLS on the backends plus independent token validation, not a written convention.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
