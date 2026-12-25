# Enterprise API Gateway Learning

A practical learning repository for Java solution architects: API gateway architecture, security, resilience, traffic management and observability with open-source technologies. It contains concept documents, decision records and 13 implemented labs.

> **Status: all 13 labs are implemented.** The Java tests that need no Docker pass. The complete Compose stacks have **not been run yet**; each lab contains scripts in `tests/` for that.

## Where to start

| Goal | Start here |
|---|---|
| Learn systematically | [15-day roadmap](LEARNING_ROADMAP.md) |
| Understand the overall picture | [Architecture overview](ARCHITECTURE_OVERVIEW.md) |
| Choose a gateway | [Gateway comparison](comparison/gateway-comparison.md), [selection matrix](comparison/selection-matrix.md) |
| Prepare a design review or interview | [Checklist](interview-preparation/solution-architect-checklist.md), [questions](interview-preparation/api-gateway-interview-questions.md) |
| Implement a lab | [Lab 01](labs/01-spring-cloud-gateway/README.md) |

```mermaid
flowchart LR
  C["Clients"] --> G["API gateway"]
  G --> S["Java microservices"]
  G -.-> K["Keycloak"]
  G -.-> R[("Redis")]
  S --> P[("PostgreSQL")]
  G & S -.-> O["Prometheus, Grafana, Jaeger"]
```

## Labs

| Lab | Topic | Main technology | Status |
|---|---|---|---|
| 01 | [Spring Cloud Gateway](labs/01-spring-cloud-gateway/README.md) | Spring Cloud Gateway | 🔨 Implemented |
| 02 | [Keycloak and JWT Security](labs/02-keycloak-jwt-security/README.md) | Keycloak, Spring Security | 🔨 Implemented |
| 03 | [Redis Rate Limiting](labs/03-redis-rate-limiting/README.md) | Redis | 🔨 Implemented |
| 04 | [Resilience and Circuit Breaker](labs/04-resilience-and-circuit-breaker/README.md) | Resilience4j | 🔨 Implemented |
| 05 | [Kong Gateway OSS](labs/05-kong-api-gateway/README.md) | Kong OSS | 🔨 Implemented |
| 06 | [Apache APISIX](labs/06-apisix-api-gateway/README.md) | Apache APISIX, etcd | 🔨 Implemented |
| 07 | [Traefik Proxy](labs/07-traefik-api-gateway/README.md) | Traefik Proxy | 🔨 Implemented |
| 08 | [API Versioning](labs/08-api-versioning/README.md) | Spring Cloud Gateway | 🔨 Implemented |
| 09 | [Canary and Blue-Green](labs/09-canary-and-blue-green/README.md) | Prometheus | 🔨 Implemented |
| 10 | [Observability](labs/10-observability/README.md) | Prometheus, Grafana | 🔨 Implemented |
| 11 | [Distributed Tracing](labs/11-distributed-tracing/README.md) | OpenTelemetry, Jaeger | 🔨 Implemented |
| 12 | [Gateway High Availability](labs/12-gateway-high-availability/README.md) | Nginx, Redis | 🔨 Implemented |
| 13 | [Enterprise API Platform](labs/13-enterprise-api-platform/README.md) | All of the main stack | 🔨 Implemented |

Status: 🔨 Implemented → ✅ Completed, after a successful run against the Compose stack. Each lab README contains the detailed status and a completion checklist.

## Documentation

| Area | Documents |
|---|---|
| **Fundamentals** | [API Gateway Introduction](docs/fundamentals/api-gateway-introduction.md) · [Reverse Proxy vs API Gateway](docs/fundamentals/reverse-proxy-vs-api-gateway.md) · [API Gateway vs Load Balancer](docs/fundamentals/api-gateway-vs-load-balancer.md) · [API Gateway vs Kubernetes Ingress](docs/fundamentals/api-gateway-vs-ingress.md) · [North-South vs East-West Traffic](docs/fundamentals/north-south-vs-east-west-traffic.md) · [API Gateway Patterns](docs/fundamentals/api-gateway-patterns.md) · [API Gateway Anti-Patterns](docs/fundamentals/api-gateway-anti-patterns.md) |
| **Architecture** | [Enterprise API Gateway Architecture](docs/architecture/enterprise-api-gateway-architecture.md) · [Microservices Routing](docs/architecture/microservices-routing.md) · [Service Discovery](docs/architecture/service-discovery.md) · [Gateway High Availability](docs/architecture/gateway-high-availability.md) · [Gateway Scaling](docs/architecture/gateway-scaling.md) · [Multi-Gateway Architecture](docs/architecture/multi-gateway-architecture.md) · [API Governance](docs/architecture/api-governance.md) |
| **Security** | [OAuth2 Overview](docs/security/oauth2-overview.md) · [OpenID Connect and JWT](docs/security/oidc-and-jwt.md) · [Keycloak Integration](docs/security/keycloak-integration.md) · [Authentication vs Authorization](docs/security/authentication-vs-authorization.md) · [Role-Based Access Control](docs/security/role-based-access-control.md) · [API Security Best Practices](docs/security/api-security-best-practices.md) |
| **Resilience** | [Rate Limiting](docs/resilience/rate-limiting.md) · [Throttling](docs/resilience/throttling.md) · [Circuit Breaker](docs/resilience/circuit-breaker.md) · [Retry and Timeout](docs/resilience/retry-and-timeout.md) · [Bulkhead Pattern](docs/resilience/bulkhead-pattern.md) · [Fault Tolerance](docs/resilience/fault-tolerance.md) |
| **Traffic management** | [Load Balancing](docs/traffic-management/load-balancing.md) · [Traffic Splitting](docs/traffic-management/traffic-splitting.md) · [Canary Deployment](docs/traffic-management/canary-deployment.md) · [Blue-Green Deployment](docs/traffic-management/blue-green-deployment.md) · [API Versioning](docs/traffic-management/api-versioning.md) |
| **Observability** | [Gateway Logging](docs/observability/logging.md) · [Gateway Metrics](docs/observability/metrics.md) · [Distributed Tracing](docs/observability/distributed-tracing.md) · [Monitoring Dashboards](docs/observability/monitoring-dashboard.md) |

### Architecture decisions

- [ADR-001: Gateway selection](docs/architecture-decisions/adr-001-gateway-selection.md), including Kong, APISIX, Traefik, and when no gateway is needed
- [ADR-002: Authentication and authorisation](docs/architecture-decisions/adr-002-centralized-security.md)
- [ADR-003: Rate limiting strategy](docs/architecture-decisions/adr-003-rate-limiting-strategy.md)
- [ADR-004: High availability](docs/architecture-decisions/adr-004-gateway-high-availability.md)

### Comparisons

[All gateways](comparison/gateway-comparison.md) · [Spring Cloud Gateway vs Kong](comparison/spring-cloud-gateway-vs-kong.md) · [Kong vs APISIX](comparison/kong-vs-apisix.md) · [Traefik vs others](comparison/traefik-vs-other-gateways.md) · [Selection matrix](comparison/selection-matrix.md)

### Reference architectures

[FinTech](reference-architectures/fintech-api-platform/README.md) · [E-commerce](reference-architectures/e-commerce-api-platform/README.md) · [Enterprise microservices](reference-architectures/enterprise-microservices-platform/README.md) · [Ten core diagrams](reference-architectures/diagrams/README.md)

### Interview preparation

[Questions](interview-preparation/api-gateway-interview-questions.md) · [Scenarios](interview-preparation/architecture-scenarios.md) · [System design exercises](interview-preparation/system-design-exercises.md) · [Architect checklist](interview-preparation/solution-architect-checklist.md)

## Prerequisites

JDK 21, Docker with Compose v2, and Git. On Windows, additionally WSL 2 and Docker Desktop. Versions, ports and installation notes: [TECHNOLOGY_STACK.md](TECHNOLOGY_STACK.md).

```bash
java -version
docker compose version
```

## Important notes

- Passwords in Compose files are lab defaults. All ports are bound to `127.0.0.1`.
- Run one lab at a time, because labs share ports.
- "Meridian Pay" and all examples are fictional.

## Repository structure

| Folder | Content |
|---|---|
| `docs/` | Concept documents and decision records |
| `labs/` | 13 labs: specification, code, Compose file and tests |
| `comparison/` | Gateway comparisons |
| `reference-architectures/` | Example architectures and diagrams |
| `docker/` | [Shared Docker configuration](docker/README.md) |
| `interview-preparation/` | Questions, scenarios and exercises |

[Contributing](CONTRIBUTING.md) · [License: MIT](LICENSE)
