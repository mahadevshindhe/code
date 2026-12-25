# Architecture Diagrams

The ten core diagrams of this repository, ready for presentations. GitHub renders Mermaid directly. For slides, export them as SVG with the [Mermaid Live Editor](https://mermaid.live).

## 1. Basic API gateway architecture

```mermaid
flowchart LR
  A["Mobile"] --> G["API Gateway"]
  B["Web"] --> G
  C["Partner"] --> G
  G --> S1["Customer service"]
  G --> S2["Order service"]
  G --> S3["Payment service"]
```

**Message**: clients know one address; the service topology can change.

## 2. Spring Cloud Gateway with microservices

```mermaid
flowchart LR
  C["Client"] --> HM
  subgraph SCG["Spring Cloud Gateway"]
    HM["Route predicate<br/>handler mapping"] --> PRE["Pre-filters<br/>correlation, auth, limit"]
    PRE --> NR["Netty routing filter"]
    POST["Post-filters<br/>headers, metrics"]
  end
  NR --> CS["customer-service"]
  NR --> OS["order-service"]
  NR --> PS["payment-service"]
  CS & OS & PS --> POST --> C
```

**Message**: filters surround the call; no blocking code on the event loop. Details in [Lab 01](../../labs/01-spring-cloud-gateway/README.md).

## 3. Keycloak JWT authentication flow

```mermaid
sequenceDiagram
  actor U as User
  participant A as App
  participant K as Keycloak
  participant G as Gateway
  participant S as Service
  A->>K: Authorise with PKCE
  U->>K: Log in
  K-->>A: Code
  A->>K: Code + verifier
  K-->>A: Access token
  A->>G: Request + token
  G->>K: Load JWKS, cached
  G->>G: Validate token and role
  G->>S: Request + token
  S->>S: Validate again, check ownership
  S-->>A: Response
```

**Message**: Keycloak is not called for each request. Details in [Lab 02](../../labs/02-keycloak-jwt-security/README.md).

## 4. Redis rate limiting

```mermaid
flowchart LR
  C["Client"] --> G1["Gateway 1"] & G2["Gateway 2"]
  G1 & G2 -->|"atomic script"| R[("Redis<br/>token bucket per client")]
  R --> D{"Token available?"}
  D -->|yes| S["Service"]
  D -->|no| X["429 + Retry-After"]
```

**Message**: a shared counter keeps quotas correct with any number of gateways. Details in [Lab 03](../../labs/03-redis-rate-limiting/README.md).

## 5. Circuit breaker request flow

```mermaid
flowchart TD
  R["Request"] --> S{"State"}
  S -->|closed| C["Call service"]
  S -->|open| F["Fallback or 503"]
  S -->|half-open| L{"Trial slot free?"}
  L -->|yes| C
  L -->|no| F
  C -->|success| OK["Response"]
  C -->|"failure or slow"| M["Record result"] --> T{"Threshold reached?"}
  T -->|yes| O["Open circuit"] --> F
  T -->|no| E["Return error"]
```

**Message**: fast failure protects gateway and service. Details in [Lab 04](../../labs/04-resilience-and-circuit-breaker/README.md).

## 6. Kong architecture

```mermaid
flowchart LR
  C["Consumer"] --> P["Kong proxy"]
  subgraph KN["Kong node, DB-less"]
    P --> RT["Router"] --> PL["Plugin chain<br/>auth, ACL, limit, transform"] --> BL["Balancer"]
  end
  F["kong.yml in Git"] --> KN
  BL --> T1["Target A"]
  BL --> T2["Target B"]
  PL -.-> R[("Redis")]
```

**Message**: one file describes the entire gateway. Details in [Lab 05](../../labs/05-kong-api-gateway/README.md).

## 7. APISIX architecture

```mermaid
flowchart LR
  O["CI or operator"] --> AD["Admin API"] --> E[("etcd")]
  subgraph DP["Data plane"]
    A1["APISIX 1"]
    A2["APISIX 2"]
  end
  E -->|"watch"| A1 & A2
  C["Client"] --> A1 & A2
  A1 & A2 --> U["Upstream services"]
```

**Message**: changes take effect without a restart; the data plane continues without etcd. Details in [Lab 06](../../labs/06-apisix-api-gateway/README.md).

## 8. Traefik Docker service discovery

```mermaid
sequenceDiagram
  participant D as Docker engine
  participant T as Traefik
  participant C as Client
  participant S as New container
  D->>S: Start with labels
  D-->>T: Event: container started
  T->>T: Build router, middleware, service
  C->>T: Request to host name
  T->>S: Forward
  S-->>C: Response
  D-->>T: Event: container stopped
  T->>T: Remove server
```

**Message**: routing follows deployment; exposure needs explicit opt-in. Details in [Lab 07](../../labs/07-traefik-api-gateway/README.md).

## 9. Canary deployment

```mermaid
flowchart LR
  C["Clients"] --> G["Gateway"]
  G -->|"95%"| S["Stable"]
  G -->|"5%"| N["Canary"]
  S & N -->|"metrics by version"| P["Prometheus"]
  P --> D{"Within thresholds?"}
  D -->|yes| U["Increase weight"]
  D -->|no| R["Weight to 0"]
  U & R --> G
```

**Message**: numbers decide, not opinions. Details in [Lab 09](../../labs/09-canary-and-blue-green/README.md).

## 10. Enterprise API platform

```mermaid
flowchart TB
  CL["App, web, partners"] --> E["CDN / WAF"] --> LB["Load balancer"]
  LB --> G1["Gateway A"] & G2["Gateway B"]
  G1 & G2 --> S1["Customer"] & S2["Order"] & S3["Payment"]
  S1 & S2 & S3 --> DB[("Databases per service")]
  G1 & G2 -.-> KC["Keycloak"]
  G1 & G2 -.-> RD[("Redis")]
  subgraph OBS["Observability"]
    PR["Prometheus"] --> GR["Grafana"]
    OC["Collector"] --> JG["Jaeger"]
  end
  G1 & G2 -.-> PR & OC
```

**Message**: stateless gateways, defined dependencies, end-to-end telemetry. Details in [Lab 13](../../labs/13-enterprise-api-platform/README.md).
