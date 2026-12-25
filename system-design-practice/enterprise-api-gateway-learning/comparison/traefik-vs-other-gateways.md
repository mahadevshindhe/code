# Traefik vs Other Gateways

**Short answer**: Traefik Proxy is excellent when **routing should follow deployments**. It is not a complete API management solution in its open-source edition.

```mermaid
flowchart LR
  D["Docker or Kubernetes events"] -->|"automatic"| T["Traefik"]
  O["Operator or CI"] -->|"explicit configuration"| K["Kong / APISIX"]
  C["Developer"] -->|"code and release"| S["Spring Cloud Gateway"]
```

## Comparison

| Question | Traefik Proxy OSS | Kong / APISIX | Spring Cloud Gateway |
|---|---|---|---|
| Where does a route come from? | Label or Kubernetes resource | Admin API or file | Configuration or code |
| Certificates | ACME built in | ✅ `acme` plugin in Kong; own process otherwise | Usually handled in front of it |
| API consumers | Not in OSS | Yes | Own development |
| JWT validation | 💰 Hub, or `forwardAuth` | Yes | Yes |
| Circuit breaker, retry | Middleware | Health checks; `api-breaker` in APISIX | Resilience4j, finest control |
| Dashboard | Included, read-only | Differs by product | None |

## What `forwardAuth` achieves

Traefik asks an external service before every request. A 2xx answer lets the request pass, and selected headers are forwarded. This enables OIDC in OSS, but adds a network call per request and another critical service.

## Choose Traefik when

- services in Docker or Kubernetes start and stop frequently;
- automated certificates matter;
- authentication takes place in the services or an upstream proxy.

## Choose another gateway when

- partners need their own keys, plans and quotas;
- complex transformations or edge logic are required;
- token validation at the edge is mandatory and Hub is not an option.

## Combination

Traefik as ingress with an API gateway behind it only for `/partner-api` is a common, sensible division. Terminate TLS in Traefik and configure the trusted proxy chain in the gateway.

**Lab**: [Lab 07](../labs/07-traefik-api-gateway/README.md) · **Details**: [Gateway comparison](gateway-comparison.md)
