# 15-Day Learning Roadmap

A structured plan for an experienced Java architect, at roughly 3 to 4 hours per day. Labs are specified but not yet implemented, so each practical exercise includes building the relevant part of the lab.

```mermaid
flowchart LR
  A["Days 1–3<br/>Fundamentals, Spring Cloud Gateway"] --> B["Days 4–5<br/>Identity and security"]
  B --> C["Days 6–7<br/>Rate limiting"]
  C --> D["Days 8–9<br/>Resilience"]
  D --> E["Days 10–11<br/>Kong, APISIX"]
  E --> F["Days 12–13<br/>Traefik, traffic management"]
  F --> G["Day 14<br/>Observability"]
  G --> H["Day 15<br/>Architecture review"]
```

**How to use it**: read first, answer the architecture questions in writing, then build. Keep your answers, because Day 15 returns to them.

## Day 1 – Gateway fundamentals

- **Concepts**: gateway role, data and control plane, reverse proxy, load balancer, traffic directions
- **Read**: [Introduction](docs/fundamentals/api-gateway-introduction.md), [Reverse proxy](docs/fundamentals/reverse-proxy-vs-api-gateway.md), [Load balancer](docs/fundamentals/api-gateway-vs-load-balancer.md), [North-south and east-west](docs/fundamentals/north-south-vs-east-west-traffic.md)
- **Practice**: draw the request path of a system you know and mark where each edge policy is enforced today
- **Outcome**: you can justify whether a system needs a gateway
- **Architecture questions**: Which policy is implemented more than once? What would stop working if the entry point failed?

## Day 2 – Patterns and routing

- **Concepts**: patterns, anti-patterns, predicates, route precedence, rewriting
- **Read**: [Patterns](docs/fundamentals/api-gateway-patterns.md), [Anti-patterns](docs/fundamentals/api-gateway-anti-patterns.md), [Microservices routing](docs/architecture/microservices-routing.md), [Ingress](docs/fundamentals/api-gateway-vs-ingress.md)
- **Practice**: [Lab 01](labs/01-spring-cloud-gateway/README.md), exercises 1 and 2
- **Outcome**: three services reachable through one gateway
- **Architecture questions**: Who owns the public URL scheme? Which logic must never enter the gateway?

## Day 3 – Spring Cloud Gateway in depth

- **Concepts**: filters, ordering, event loop, error contract, correlation
- **Read**: [Service discovery](docs/architecture/service-discovery.md), [Enterprise architecture](docs/architecture/enterprise-api-gateway-architecture.md)
- **Practice**: [Lab 01](labs/01-spring-cloud-gateway/README.md), exercises 3 to 6
- **Outcome**: Lab 01 complete, with tests
- **Architecture questions**: What does one blocking filter cost? Which errors does the gateway create itself?

## Day 4 – OAuth2, OIDC and JWT

- **Concepts**: grants, PKCE, tokens, validation, audience
- **Read**: [OAuth2](docs/security/oauth2-overview.md), [OIDC and JWT](docs/security/oidc-and-jwt.md), [Keycloak](docs/security/keycloak-integration.md)
- **Practice**: [Lab 02](labs/02-keycloak-jwt-security/README.md), exercises 1 to 3
- **Outcome**: the gateway accepts only valid tokens with the correct audience
- **Architecture questions**: How long does a stolen token work? What happens when the identity provider fails?

## Day 5 – Authorisation and API security

- **Concepts**: coarse and object-level authorisation, RBAC, OWASP API Top 10
- **Read**: [Authentication vs authorisation](docs/security/authentication-vs-authorization.md), [RBAC](docs/security/role-based-access-control.md), [Best practices](docs/security/api-security-best-practices.md), [ADR-002](docs/architecture-decisions/adr-002-centralized-security.md)
- **Practice**: [Lab 02](labs/02-keycloak-jwt-security/README.md), exercises 4 to 7
- **Outcome**: Lab 02 complete, including ownership checks
- **Architecture questions**: Which checks can only the service perform? How do you prove it to an auditor?

## Day 6 – Rate limiting

- **Concepts**: algorithms, keys, quotas, response headers
- **Read**: [Rate limiting](docs/resilience/rate-limiting.md), [ADR-003](docs/architecture-decisions/adr-003-rate-limiting-strategy.md)
- **Practice**: [Lab 03](labs/03-redis-rate-limiting/README.md), exercises 1 to 4
- **Outcome**: plan-based quotas with informative 429 responses
- **Architecture questions**: Which key is fair to clients behind NAT? What does the sum of all quotas mean for capacity?

## Day 7 – Throttling and distributed limits

- **Concepts**: load shedding, concurrency, consistency, failure mode of the store
- **Read**: [Throttling](docs/resilience/throttling.md), [Gateway scaling](docs/architecture/gateway-scaling.md)
- **Practice**: [Lab 03](labs/03-redis-rate-limiting/README.md), exercises 5 to 7
- **Outcome**: one quota proven across two instances
- **Architecture questions**: Fail open or closed, for which endpoints? When is Redis not needed?

## Day 8 – Timeouts, retries and circuit breakers

- **Concepts**: deadline budget, idempotency, jitter, breaker states
- **Read**: [Retry and timeout](docs/resilience/retry-and-timeout.md), [Circuit breaker](docs/resilience/circuit-breaker.md)
- **Practice**: [Lab 04](labs/04-resilience-and-circuit-breaker/README.md), exercises 1 to 4
- **Outcome**: a breaker observed in all three states
- **Architecture questions**: Which layer retries? Does the budget fit within the client timeout?

## Day 9 – Bulkheads and fault tolerance

- **Concepts**: isolation, Little's Law, degraded modes, failure drills
- **Read**: [Bulkhead](docs/resilience/bulkhead-pattern.md), [Fault tolerance](docs/resilience/fault-tolerance.md)
- **Practice**: [Lab 04](labs/04-resilience-and-circuit-breaker/README.md), exercises 5 to 7
- **Outcome**: payments remain fast while another service stalls
- **Architecture questions**: What may customers still do in each failure? Who approved the fallback?

## Day 10 – Kong Gateway OSS

- **Concepts**: services, routes, consumers, plugins, DB-less mode, OSS boundary
- **Read**: [Spring Cloud Gateway vs Kong](comparison/spring-cloud-gateway-vs-kong.md), [API governance](docs/architecture/api-governance.md)
- **Practice**: [Lab 05](labs/05-kong-api-gateway/README.md), at least exercises 1 to 4 and 7
- **Outcome**: merchant onboarding as a configuration change
- **Architecture questions**: Which required features are Enterprise only? How do you obtain security patches?

## Day 11 – Apache APISIX

- **Concepts**: etcd, Admin API, dynamic configuration, upstreams
- **Read**: [Kong vs APISIX](comparison/kong-vs-apisix.md), [Load balancing](docs/traffic-management/load-balancing.md), [Gateway comparison](comparison/gateway-comparison.md)
- **Practice**: [Lab 06](labs/06-apisix-api-gateway/README.md), at least exercises 1 to 3, 5 and 6
- **Outcome**: a route changed under load without a restart
- **Architecture questions**: Is dynamic change worth operating etcd? How are manual changes prevented?

## Day 12 – Traefik and service discovery

- **Concepts**: providers, routers, middlewares, TLS, limits of a proxy
- **Read**: [Traefik vs other gateways](comparison/traefik-vs-other-gateways.md), [Multi-gateway architecture](docs/architecture/multi-gateway-architecture.md), [ADR-001](docs/architecture-decisions/adr-001-gateway-selection.md)
- **Practice**: [Lab 07](labs/07-traefik-api-gateway/README.md), at least exercises 1 to 5
- **Outcome**: a service becomes routable through labels alone
- **Architecture questions**: Who may publish a route? Where does the proxy stop being sufficient?

## Day 13 – Versioning and progressive delivery

- **Concepts**: versioning, deprecation, canary, blue-green, rollback
- **Read**: [API versioning](docs/traffic-management/api-versioning.md), [Traffic splitting](docs/traffic-management/traffic-splitting.md), [Canary](docs/traffic-management/canary-deployment.md), [Blue-green](docs/traffic-management/blue-green-deployment.md)
- **Practice**: [Lab 08](labs/08-api-versioning/README.md), exercises 2 to 4; [Lab 09](labs/09-canary-and-blue-green/README.md), exercises 1, 4 and 6
- **Outcome**: an automatic rollback based on measured errors
- **Architecture questions**: Which numbers decide a promotion? When may v1 be removed?

## Day 14 – Observability

- **Concepts**: RED, percentiles, structured logs, traces, sampling
- **Read**: [Metrics](docs/observability/metrics.md), [Logging](docs/observability/logging.md), [Tracing](docs/observability/distributed-tracing.md), [Dashboards](docs/observability/monitoring-dashboard.md)
- **Practice**: [Lab 10](labs/10-observability/README.md), exercises 2 to 5; [Lab 11](labs/11-distributed-tracing/README.md), exercises 1 to 3
- **Outcome**: an injected fault found through dashboard and trace
- **Architecture questions**: Which alert means that customers are affected? What must never appear in telemetry?

## Day 15 – Enterprise architecture and design review

- **Concepts**: high availability, integration of all policies, defending decisions
- **Read**: [High availability](docs/architecture/gateway-high-availability.md), [ADR-004](docs/architecture-decisions/adr-004-gateway-high-availability.md), [FinTech reference](reference-architectures/fintech-api-platform/README.md), [Architect checklist](interview-preparation/solution-architect-checklist.md)
- **Practice**: [Lab 12](labs/12-gateway-high-availability/README.md), exercises 1, 2 and 4; design review of [Lab 13](labs/13-enterprise-api-platform/README.md) on paper, using the checklist
- **Outcome**: a 15-minute presentation of a justified platform design
- **Architecture questions**: What is the largest remaining single point of failure? Which decision would you reverse, and on what evidence?

## After day 15

Building Lab 13 completely takes more than one day; plan another one to two weeks. Then complete the exercises you skipped and work through the [system design exercises](interview-preparation/system-design-exercises.md).
