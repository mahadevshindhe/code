# Service Mesh

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A **service mesh** is an infrastructure layer that handles service-to-service communication. Proxies intercept the traffic and provide encryption, identity, traffic control and telemetry, so applications do not have to implement them.

```mermaid
flowchart TB
    subgraph CP["Control plane (istiod, Linkerd control plane)"]
        CFG["Configuration<br/>and discovery"]
        CA["Certificate<br/>authority"]
    end
    subgraph PodA["Pod: orders"]
        A["App"] <-->|"localhost"| PA["Proxy"]
    end
    subgraph PodB["Pod: payments"]
        PB["Proxy"] <-->|"localhost"| B["App"]
    end
    PA <==>|"mTLS + retries + metrics"| PB
    CP -.->|"routes, policy, certs"| PA
    CP -.->|"routes, policy, certs"| PB
```

| Part | Job | If it fails |
|---|---|---|
| **Data plane** | Proxies that carry every request | Traffic through that proxy stops |
| **Control plane** | Pushes configuration, service endpoints and certificates to proxies | Existing traffic continues with the last known config; changes, new proxies and eventually certificate renewal stop |

### What it provides

| Capability | Examples |
|---|---|
| **Security** | Automatic mutual TLS, workload identity, "only `orders` may call `payments`" |
| **Traffic control** | Canary splits, header routing, mirroring, fault injection |
| **Resilience** | Timeouts, retries, outlier detection, connection limits |
| **Observability** | Uniform request rate, error rate and latency for every service pair |

## 2. Why It Matters for an Architect

- **Consistency across languages.** Java, Go and Python services get the same mTLS and metrics without three libraries.
- **Policy without redeploying.** Changing a canary weight or access rule is a configuration change.
- **It has a real price.** You pay in latency, memory, upgrades, and a harder debugging path. A few Java services on one stack rarely need it.
- **It does not understand your business.** A mesh can retry an HTTP call, but it does not know whether the call is safe to repeat, or what a useful fallback is.
- **Behaviour now lives in two places.** Retries in both the app and the mesh multiply.

## 3. Scenario: Sidecar vs Sidecar-less

The classic design puts a proxy in every pod. Istio's **ambient mode** splits the work: a per-node proxy handles L4, and optional **waypoint** proxies handle L7.

```mermaid
flowchart LR
    subgraph Sidecar["Sidecar mode: a proxy in every pod"]
        direction LR
        S1["App + Envoy"] <==>|"mTLS, L7"| S2["App + Envoy"]
    end
    subgraph Ambient["Ambient mode"]
        direction LR
        A1["App"] --> Z1["ztunnel<br/>node A, L4"]
        Z1 ==>|"mTLS"| WP["Waypoint proxy<br/>L7, only if needed"]
        WP ==>|"mTLS"| Z2["ztunnel<br/>node B, L4"]
        Z2 --> A2["App"]
    end
```

| | Sidecar | Ambient |
|---|---|---|
| Memory | One proxy per pod | One per node, plus waypoints |
| Adopting or upgrading | Restart pods | No pod restarts for the application |
| L7 features | Always present | Only where a waypoint is deployed |
| Isolation | Proxy shared by nobody | ztunnel shared by all pods on a node |
| Extra hops for L7 | Two proxies, both local | Through the waypoint, possibly on another node |

### Common choices

| Mesh | Data plane | Choose when |
|---|---|---|
| **Istio** | Envoy sidecars, or ztunnel + Envoy waypoints | You need the widest feature set |
| **Linkerd** | Small purpose-built Rust proxy | You want mTLS, metrics and simplicity |
| **Cilium** | eBPF in the kernel for L3/L4, Envoy for L7 | You already use Cilium networking |

## 4. Scenario: mTLS and Authorisation

Plain TLS proves who the server is. **Mutual** TLS also proves who the client is. The mesh issues each workload a short-lived certificate tied to its Kubernetes service account, and rotates it automatically.

```mermaid
sequenceDiagram
    participant CA as Mesh CA
    participant O as orders proxy
    participant P as payments proxy
    participant App as payments app
    CA-->>O: cert for shop/orders
    CA-->>P: cert for shop/payments
    O->>P: TLS handshake, both present certificates
    P->>P: identity = shop/orders, is it allowed?
    alt allowed by policy
        P->>App: forward request
        App-->>O: response, via proxies
    else not allowed
        P-->>O: 403
    end
```

```yaml
# Istio: require mTLS in the namespace, and allow only orders to charge payments.
apiVersion: security.istio.io/v1
kind: PeerAuthentication
metadata: { name: default, namespace: shop }
spec:
  mtls: { mode: STRICT }
---
apiVersion: security.istio.io/v1
kind: AuthorizationPolicy
metadata: { name: payments-callers, namespace: shop }
spec:
  selector: { matchLabels: { app: payments } }
  action: ALLOW
  rules:
    - from: [{ source: { principals: ["cluster.local/ns/shop/sa/orders"] } }]
      to: [{ operation: { methods: ["POST"], paths: ["/charges"] } }]
```

Methods and paths are L7 attributes. In ambient mode this policy must be attached to a waypoint using `targetRefs`, because ztunnel only sees L4.

mTLS proves which **workload** is calling. It says nothing about the **end user**, so the user's token must still be passed along and checked.

Migrate in steps: start in `PERMISSIVE` mode (accept both), confirm on dashboards that all traffic is encrypted, then switch to `STRICT`.

## 5. Scenario: A Canary Release

```mermaid
flowchart LR
    C["Callers"] --> R{"Mesh route"}
    R -->|"95 %"| V1["payments v1<br/>10 pods"]
    R -->|"5 %"| V2["payments v2<br/>1 pod"]
    V2 -.->|"error rate, p99"| M["Metrics"]
    M -.->|"healthy: raise weight<br/>unhealthy: set to 0"| R
```

Without a mesh, 5 % of traffic requires roughly 1 pod in 20. With a mesh the traffic share is **independent of the pod count**.

```yaml
apiVersion: networking.istio.io/v1
kind: VirtualService
metadata: { name: payments, namespace: shop }
spec:
  hosts: [payments]
  http:
    - timeout: 2s
      retries:
        attempts: 0            # charging is not safe to repeat blindly
      route:
        - destination: { host: payments, subset: v1 }
          weight: 95
        - destination: { host: payments, subset: v2 }
          weight: 5
---
apiVersion: networking.istio.io/v1
kind: DestinationRule
metadata: { name: payments, namespace: shop }
spec:
  host: payments
  trafficPolicy:
    outlierDetection:          # remove a failing instance from the pool
      consecutive5xxErrors: 5
      interval: 10s
      baseEjectionTime: 30s
      maxEjectionPercent: 50
  subsets:
    - { name: v1, labels: { version: v1 } }
    - { name: v2, labels: { version: v2 } }
```

In ambient mode, prefer the Kubernetes Gateway API `HTTPRoute`; Istio's documentation lists `VirtualService` support there as alpha. Tools such as Argo Rollouts and Flagger automate the weight changes. See [Deployment Strategies](../../13-cloud-and-devops/deployment-strategies).

## 6. Scenario: Mesh or Library Resilience?

```mermaid
flowchart LR
    subgraph App["In the application (Resilience4j)"]
        F["Business fallback"]
        CB["Circuit breaker per dependency"]
        I["Idempotency knowledge"]
    end
    subgraph Mesh["In the mesh"]
        O["Eject bad instances"]
        T["Default timeouts"]
        M["mTLS, metrics"]
    end
    App -->|"request"| Mesh --> N["Remote service"]
```

| Need | Better place | Why |
|---|---|---|
| Fallback to cached or default data | Application | Only the app knows a sensible substitute |
| Remove one bad instance | Mesh | It sees every endpoint |
| Fail fast when the whole dependency is down | Application | An open breaker skips the network call completely |
| Timeout | Both | App deadline must be the outer one |
| Retry | **One of them only** | Attempts multiply |
| Encryption and identity | Mesh | Uniform, rotated automatically |

**The multiplication trap.** Istio's documented default is two retries for a narrow set of failures (`connect-failure`, `refused-stream`, `unavailable`, `cancelled`), so up to 3 tries. If the app also makes 3 attempts, one user request may produce **9** calls. Request timeouts are *disabled* by default in Istio, so set them explicitly.

## 7. Scenario: Do You Need One?

```mermaid
flowchart TB
    Q1{"On Kubernetes with<br/>more than ~20 services?"} -->|no| N["Use libraries<br/>and Kubernetes features"]
    Q1 -->|yes| Q2{"Need mTLS everywhere,<br/>several languages, or<br/>fine traffic control?"}
    Q2 -->|no| N
    Q2 -->|yes| Q3{"Is there a platform team<br/>to run and upgrade it?"}
    Q3 -->|no| L["Managed mesh, or<br/>the simplest one"]
    Q3 -->|yes| Y["Adopt gradually:<br/>observe → mTLS → policy → traffic"]
```

The service count is a rule of thumb. The actual requirement, such as a compliance rule for encryption in transit, matters more.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Mesh vs libraries | Uniform and language-neutral; more infrastructure | Business-aware, easy to debug; repeated per language |
| Sidecar vs ambient | Mature, per-pod isolation; more memory, pod restarts | Cheaper, simpler upgrades; newer, shared node proxy |
| Istio vs Linkerd | Most features and integrations; steep learning curve | Easy to operate; fewer features |
| STRICT vs PERMISSIVE mTLS | Real guarantee; breaks clients outside the mesh | Smooth migration; plaintext still accepted |
| Mesh-wide rollout vs per namespace | Consistent | Smaller blast radius while learning |

## 9. Anti-patterns

- **Mesh as a first step:** adopting it for five services with no platform team.
- **Retries at every layer:** app × mesh × gateway.
- **Assuming the mesh replaces circuit-breaker fallbacks.**
- **Leaving PERMISSIVE on forever** and reporting that "everything is encrypted".
- **Dropping user authorisation** because workloads are authenticated.
- **Tracing without propagation:** the mesh creates spans, but the application must forward the trace headers or traces break apart.
- **No upgrade plan:** meshes release often and support only a few recent versions.

## 10. Java / Spring Toolkit

| Need | Approach |
|---|---|
| Discovery | Call the Kubernetes service name; drop Eureka and client-side load balancing inside the mesh |
| Trace propagation | Micrometer Tracing / OpenTelemetry forwards `traceparent` |
| Fallbacks and breakers | Keep [Resilience4j](../circuit-breaker-resilience4j) for business-aware behaviour |
| Startup and shutdown order | Native Kubernetes sidecars, readiness probes, `server.shutdown=graceful` |
| End-user identity | Spring Security resource server, still validating the JWT |

```java
// Inside a mesh the client is plain HTTP; the proxy upgrades it to mTLS.
// Do not add retries here if the mesh already retries this route.
RestClient payments = RestClient.builder()
        .baseUrl("http://payments:8080")
        .build();
```

## 11. Design Checklist

- [ ] The problem the mesh solves is written down, with alternatives considered
- [ ] A named team owns installation, upgrades and incidents
- [ ] Added latency and memory measured under real load
- [ ] Retries configured in exactly one layer per call
- [ ] Explicit timeouts set on routes
- [ ] mTLS moved to STRICT, with exceptions listed
- [ ] Default-deny authorisation, with explicit allow rules
- [ ] Applications propagate trace headers and user tokens
- [ ] Control-plane failure tested: traffic keeps flowing
- [ ] Rollout is per namespace with a way back

---

## 12. Interview Questions

1. **What is a service mesh?**
   An infrastructure layer of proxies, managed by a control plane, that handles security, traffic control and telemetry for service-to-service calls.

2. **Control plane vs data plane?**
   The data plane carries requests. The control plane configures it. If the control plane is down, existing traffic continues on the last known configuration.

3. **Service mesh vs API gateway?**
   A gateway manages traffic from outside (north-south) with API concerns such as client authentication and quotas. A mesh manages internal traffic (east-west). They complement each other.

4. **Does a mesh replace Resilience4j?**
   Only partly. It handles instance ejection, timeouts and simple retries, but not business fallbacks or knowledge of which operations are safe to retry.

5. **What does mTLS give you that TLS does not?**
   The server also verifies the client's identity, which allows rules such as "only orders may call payments".

6. **What is ambient mode?**
   Istio's sidecar-less design: a per-node ztunnel provides L4 and mTLS, and optional waypoint proxies provide L7 features.

7. **When would you not use a mesh?**
   Few services, one language, no platform team, very tight latency limits, or when NetworkPolicies and libraries already meet the need.

8. **Why are my traces broken even though the mesh does tracing?**
   The proxy cannot link an incoming request to the outgoing ones. The application must copy the trace headers.

---

## 13. References

- Istio documentation: *Traffic Management*, *Security*, *Ambient Mode*, *VirtualService* reference (istio.io)
- Linkerd documentation (linkerd.io)
- Cilium Service Mesh documentation (docs.cilium.io)
- William Morgan, *The Service Mesh: What Every Software Engineer Needs to Know* (Buoyant)
- Lee Calcote, Zack Butcher, *Istio: Up and Running* (2019)
- Kubernetes documentation, *Sidecar Containers*
