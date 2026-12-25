# Service Discovery

## 1. What is the concept?

Service discovery maps a logical service name to healthy network addresses at runtime, replacing static IP lists.

## 2. Why is it required?

Containers are replaced continuously. A gateway with stale addresses sends traffic to nothing, or worse, to another workload that inherited the IP.

## 3. Business problem it solves

It removes manual configuration from scaling and deployment, so capacity can follow demand and failed instances leave rotation without an operator.

## 4. Architecture and design

| Model | Who resolves | Examples | Trade-off |
|---|---|---|---|
| Client-side | Gateway queries a registry | Spring Cloud LoadBalancer with Eureka or Consul | Rich balancing, needs a client library |
| Server-side | A stable virtual address balances | Kubernetes Service | Simple, less control |
| DNS-based | Resolver returns addresses | Docker Compose, headless Service | Universal, caching hazards |
| Provider watch | Gateway watches the platform API | Traefik Docker provider, ingress controllers | Immediate, needs platform API access |

## 5. How it works internally

A registry entry is a lease: the instance renews it, and after missed heartbeats it is evicted. There is always a window in which a dead instance is still listed. Passive checks (observe failures) and active checks (probe) at the gateway close that window.

DNS adds caching. The JVM caches successful lookups (30 seconds by default without a security manager), and pooled connections stay on old addresses regardless of DNS.

## 6. Real-world enterprise example

A logistics firm on Docker Compose scaled `tracking` from 1 to 4 replicas and saw no change: the gateway reused existing connections to the first container. Moving to provider-based discovery, with a bounded connection lifetime, distributed the load.

## 7. Architecture diagram

```mermaid
sequenceDiagram
  participant I as Order instance
  participant R as Registry or platform API
  participant G as Gateway
  I->>R: Register or start
  R-->>G: Endpoint added
  G->>I: Route traffic
  I--xR: Heartbeat stops
  Note over G,I: Stale window: passive health checks protect requests
  R-->>G: Endpoint removed
```

## 8. Advantages and disadvantages

**Advantages**

- Scaling and replacement need no gateway change
- Only healthy instances receive traffic

**Disadvantages**

- The registry is another critical dependency
- Eventual consistency produces a stale window

## 9. Design considerations

- On Kubernetes use the platform's discovery; adding Eureka duplicates it.
- Choose behaviour when the registry is down: keep last known endpoints.
- Access to the Docker socket is root-equivalent. Restrict it with a socket proxy.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Eureka on Kubernetes by habit | Two sources of truth; use Services and EndpointSlices |
| Discovery without health checks | Registered is not the same as healthy |
| Auto-exposing every discovered service | Internal admin APIs become public; require explicit opt-in |

## 11. When to use and when not to use

**Good fit**

- Dynamic, containerised or autoscaled backends
- Many services with frequent deployment

**Poor fit or caution**

- A few stable VMs behind a load balancer DNS name

## 12. Related practical labs

- [Lab 07 – Traefik Proxy](../../labs/07-traefik-api-gateway/README.md)
- [Lab 06 – Apache APISIX](../../labs/06-apisix-api-gateway/README.md)
- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)

## 13. Interview questions

1. **What happens in the first seconds after an instance crashes?**<br/>It is still listed; passive checks, a short connect timeout and a safe retry cover the gap.
2. **Why did scaling not spread the load?**<br/>Connection pooling or DNS caching keeps traffic on old instances.
3. **How do you secure Traefik's Docker discovery?**<br/>A read-only socket proxy and `exposedByDefault=false`.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
