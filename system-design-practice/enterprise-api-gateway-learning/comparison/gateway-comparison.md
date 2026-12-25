# Gateway Comparison

Status: **24 December 2026**, for the versions in [TECHNOLOGY_STACK.md](../TECHNOLOGY_STACK.md). Editions change; check the linked sources before a decision.

**Legend**: ✅ in the open-source edition · 🟡 possible with your own code or an additional component · 💰 commercial edition · ❌ not available

## Feature matrix

| Criterion | Spring Cloud Gateway | Kong Gateway OSS | Apache APISIX | Traefik Proxy OSS |
|---|---|---|---|---|
| **Routing** | ✅ Predicates, Java or YAML | ✅ Path, host, method, header; expressions router | ✅ Radix tree, variables, priorities | ✅ Rule language with priority |
| **Authentication** | ✅ Through Spring Security: JWT, OAuth2, OIDC | ✅ Key, JWT, basic, HMAC, LDAP · 💰 OpenID Connect plugin | ✅ Key, JWT, OIDC, LDAP, HMAC and others | ✅ Basic, digest, `forwardAuth` · 💰 JWT, OIDC, API key |
| **Authorisation** | ✅ Spring Security rules | ✅ ACL by consumer group · 💰 OPA plugin | ✅ ACL, OPA, Casbin, Keycloak plugins | 🟡 `forwardAuth`, IP allow list · 💰 OPA |
| **Rate limiting** | ✅ Redis token bucket, Bucket4j | ✅ `rate-limiting`, local or Redis · 💰 advanced plugin with sliding window | ✅ `limit-req`, `limit-count`, `limit-conn`, with Redis | ✅ Token bucket per instance; see note 1 for Redis |
| **Load balancing** | ✅ Spring Cloud LoadBalancer | ✅ Weighted, hashing, least connections, latency | ✅ Weighted, `chash`, `least_conn`, `ewma` | ✅ Weighted and further strategies |
| **Service discovery** | ✅ Through Spring Cloud: Eureka, Consul, Kubernetes | ✅ DNS; Kubernetes through controller | ✅ DNS, Consul, Eureka, Nacos, Kubernetes | ✅ Docker, Kubernetes, Consul and others |
| **Dynamic configuration** | 🟡 Refresh of routes, own process needed | ✅ Admin API; `/config` in DB-less mode | ✅ Admin API with etcd, without restart | ✅ Providers, without restart |
| **Plugin ecosystem** | ✅ Java filters, Spring libraries | ✅ Large; some plugins 💰 | ✅ Large, in the open-source project | ✅ Middlewares; plugins in Go or WASM |
| **Observability** | ✅ Micrometer, OpenTelemetry | ✅ Prometheus, OpenTelemetry, log plugins | ✅ Prometheus, OpenTelemetry, SkyWalking, loggers | ✅ Metrics, traces, access logs |
| **Kubernetes** | 🟡 Runs as an application, no own ingress controller | ✅ Kong Ingress Controller, see note 2 | ✅ APISIX Ingress Controller | ✅ Ingress, CRDs, Gateway API |
| **Docker** | ✅ Build your own image | ✅ Official OSS images up to 3.9 | ✅ Official images | ✅ Official images, label-based discovery |
| **High availability** | ✅ Stateless instances | ✅ DB-less nodes or shared database · 💰 hybrid control plane as a managed offering | ✅ Stateless data plane, etcd cluster | ✅ Stateless routing · 💰 distributed certificates |
| **Operational complexity** | Low for Java teams | Medium | Medium to high because of etcd | Low |
| **Java integration** | ✅ Native | 🟡 No official Java plugin route | ✅ Java plugin runner as a separate process | ❌ |
| **License** | Apache-2.0 | Apache-2.0 | Apache-2.0 | MIT |

**Note 1**: Traefik's documentation is not uniform. The feature matrix lists "Distributed Rate Limit" as commercial, while the reference for the `rateLimit` middleware describes `redis` options in Traefik Proxy. Test this with your version before relying on it.

**Note 2**: Kong forum reports state that the controller needs a license with Gateway 3.10 and newer. Clarify this with Kong.

## Operating model

```mermaid
flowchart LR
  subgraph Library["Framework in your application"]
    SCG["Spring Cloud Gateway"]
  end
  subgraph Product["Product with plugins"]
    KONG["Kong"]
    APX["APISIX + etcd"]
  end
  subgraph Proxy["Platform proxy"]
    TRF["Traefik"]
  end
  Library --- Product --- Proxy
```

This difference matters more than individual features. With Spring Cloud Gateway you **develop**, with Kong and APISIX you **operate and configure**, with Traefik you **let the platform configure**.

## What is deliberately missing

There are no performance figures. Published benchmarks depend heavily on plugins, TLS, payload and hardware. Measure with your own policy, as in Lab 12.

## Sources

- [Spring Cloud Gateway reference](https://docs.spring.io/spring-cloud-gateway/reference/)
- [Kong plugin hub](https://developer.konghq.com/plugins/) and [Kong OSS repository](https://github.com/Kong/kong)
- [APISIX plugin documentation](https://apisix.apache.org/docs/apisix/plugins/overview/)
- [Traefik feature matrix](https://doc.traefik.io/traefik/features/) and [rateLimit reference](https://doc.traefik.io/traefik/reference/routing-configuration/http/middlewares/ratelimit/)
