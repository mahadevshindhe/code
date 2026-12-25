# API Security Best Practices

## 1. What is the concept?

A layered set of controls for APIs covering transport, identity, authorisation, input, consumption, configuration and monitoring, prioritised by realistic attack paths.

## 2. Why is it required?

APIs expose business operations directly. Attackers use valid credentials and normal-looking requests, which perimeter controls do not recognise.

## 3. Business problem it solves

It reduces breach likelihood and impact, and supports evidence for frameworks such as PCI DSS or ISO 27001.

## 4. Architecture and design

| OWASP API Top 10 (2023) | Gateway contributes | Service must do |
|---|---|---|
| API1 Object-level authorisation | Nothing sufficient | Ownership checks |
| API2 Broken authentication | Token validation | Validate again |
| API3 Property-level authorisation | Optional schema check | Explicit request and response DTOs |
| API4 Resource consumption | Quotas, body limits, timeouts | Pagination limits |
| API5 Function-level authorisation | Path rules | Method rules |
| API6 Sensitive business flows | Bot signals, quotas | Business velocity limits |
| API7 SSRF | Egress policy | URL allow-list |
| API8 Misconfiguration | Hardened defaults, headers | Hardened defaults |
| API9 Inventory | Route catalogue | Retire old versions |
| API10 Unsafe consumption | Egress control | Validate third-party responses |

## 5. How it works internally

Order the gateway checks from cheap to expensive: connection and body limits, route allow-list, pre-authentication IP limit, token validation, per-identity quota, then proxying. This keeps attackers from consuming expensive resources with cheap requests.

At the outermost hop, strip client-supplied `X-User-*` headers and configure trusted proxies. Current Spring Cloud Gateway releases ignore `X-Forwarded-*` unless `spring.cloud.gateway.server.webflux.trusted-proxies` is set.

## 6. Real-world enterprise example

A loyalty scheme lost points to credential stuffing. Per-IP limits did not help because attackers rotated addresses. Per-account login limits, breached-password checks and step-up authentication on redemption did.

## 7. Architecture diagram

```mermaid
flowchart LR
  R["Request"] --> A["Size and TLS checks"] --> B["Route allow-list"] --> C["IP limit"] --> D["Token validation"] --> E["Identity quota"] --> F["Service"]
  F --> G["Input validation"] --> H["Ownership check"] --> I["DTO mapping"]
```

## 8. Advantages and disadvantages

**Advantages**

- Layers cover each other's failure
- Most controls are configuration

**Disadvantages**

- Each control adds latency and false positives
- Overlapping rules complicate support

## 9. Design considerations

- Keep secrets out of URLs, because paths and queries are logged.
- Return generic errors externally, with a correlation ID for diagnosis.
- Scan images and dependencies, and patch the gateway as internet-facing software.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Relying on a WAF for authorisation | It cannot see ownership |
| Actuator or Admin API exposed | Bind to a private interface; never route to it |
| Verbose upstream errors | Map to problem details and log internally |
| Wildcard CORS with credentials | Allow-list origins; CORS is not access control either |

## 11. When to use and when not to use

**Good fit**

- Apply the baseline to every external API
- Add mTLS or DPoP for high-value operations

**Poor fit or caution**

- Do not apply partner-grade friction to public read-only data

## 12. Related practical labs

- [Lab 02 – Keycloak and JWT Security](../../labs/02-keycloak-jwt-security/README.md)
- [Lab 03 – Redis Rate Limiting](../../labs/03-redis-rate-limiting/README.md)
- [Lab 05 – Kong Gateway OSS](../../labs/05-kong-api-gateway/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **Which OWASP API risk can a gateway not solve?**<br/>Object-level authorisation, because it lacks domain data.
2. **How do you protect an unauthenticated login endpoint?**<br/>Per-account and per-IP limits, bot detection, uniform errors and MFA.
3. **What is the first hardening step for Kong or APISIX?**<br/>Restrict the Admin API to a private network and replace default credentials.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
