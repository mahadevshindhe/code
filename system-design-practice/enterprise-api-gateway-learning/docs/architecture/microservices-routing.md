# Microservices Routing

## 1. What is the concept?

Routing maps an external request to an internal destination using predicates such as host, path, method, header or weight, optionally rewriting it on the way.

## 2. Why is it required?

The external URL is a long-lived contract while the service topology changes monthly. Routing absorbs the difference.

## 3. Business problem it solves

Services can be split, merged or relocated without client releases, which matters most for mobile apps and partners whose upgrade cycle you do not control.

## 4. Architecture and design

Choose one external scheme and apply it everywhere:

- **Path-based**: `/api/v1/orders/**`. Simple, one certificate, most common.
- **Host-based**: `orders.api.example.com`. Clean isolation, more DNS and certificates.
- **Header-based**: useful for canary and versioning, invisible in browsers and many logs.

Routes should name **capabilities** ("orders"), never deployables ("order-svc-v2-java").

## 5. How it works internally

Spring Cloud Gateway evaluates routes in ascending `order` and takes the **first** whose predicates all match. Kong ranks by specificity, APISIX uses a radix tree plus priority, and Traefik defaults to rule length unless a priority is set. The same overlapping rules can therefore route differently after a product migration.

```yaml
spring:
  cloud:
    gateway:
      server:
        webflux:
          routes:
            - id: orders-v1
              uri: http://order-service:8082
              predicates:
                - Path=/api/v1/orders/**
              filters:
                - RewritePath=/api/v1/(?<rest>.*), /${rest}
```

In a properties-aware YAML file escape the replacement as `$\{rest}`, otherwise Spring resolves it as a placeholder.

## 6. Real-world enterprise example

A bank's `/accounts/**` route matched before `/accounts/statements/**`, so statements went to the wrong service and returned 404. A contract test that asserts the matched route ID for each public URL now runs on every route change.

## 7. Architecture diagram

```mermaid
flowchart TD
  R["GET /api/v1/orders/42"] --> A{"Path /api/v1/customers/** ?"}
  A -->|no| B{"Path /api/v1/orders/** ?"}
  B -->|yes| F["Rewrite to /orders/42"]
  F --> O["order-service:8082"]
  B -->|no| C{"Path /api/v1/payments/** ?"}
  C -->|no| N["404 problem+json"]
```

## 8. Advantages and disadvantages

**Advantages**

- Stable external contract over changing internals
- Enables canary, versioning and strangler migration

**Disadvantages**

- Overlapping rules fail silently
- Rewriting complicates log correlation

## 9. Design considerations

- Log both the original and the rewritten path with the route ID.
- Avoid a catch-all route to a backend; unmatched requests should return 404 at the edge.
- Normalise paths once. Differences in handling `//`, `..` or `%2F` between gateway and service cause authorisation bypass.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Relying on declaration order by accident | Set explicit order or priority on overlapping routes |
| Authorising on the raw path | Encoding tricks bypass rules; authorise on the normalised path in the service too |
| Exposing `/actuator/**` through a wildcard | Allow-list public paths |

## 11. When to use and when not to use

**Good fit**

- Path routing for most enterprise APIs
- Header routing for canary and opt-in previews

**Poor fit or caution**

- No content-based routing on large bodies, since it forces buffering
- No routing on user attributes that belong in service logic

## 12. Related practical labs

- [Lab 01 – Spring Cloud Gateway](../../labs/01-spring-cloud-gateway/README.md)
- [Lab 08 – API Versioning](../../labs/08-api-versioning/README.md)
- [Lab 09 – Canary and Blue-Green](../../labs/09-canary-and-blue-green/README.md)

## 13. Interview questions

1. **Two routes match the same request. Which wins?**<br/>It depends on the product. Name the rule for yours and set explicit priorities.
2. **How do you test routing?**<br/>Table-driven tests from public URL to route ID and rewritten path, run in CI.
3. **Why avoid body-based routing?**<br/>It buffers the body, adding memory pressure and latency.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
