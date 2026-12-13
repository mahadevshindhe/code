# Load Balancers

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

A **load balancer** (LB) spreads incoming traffic across a pool of backends so that no single one is overwhelmed. It also removes unhealthy backends from rotation and gives clients one stable address while the pool changes behind it. It is what makes horizontal scaling ([Scalability](../../01-fundamentals/scalability)) and redundancy ([Availability](../../01-fundamentals/availability-and-reliability)) work in practice.

```
                    ┌──────────────┐      ┌─► backend 1
clients ──► VIP ──► │ load balancer│ ─────┼─► backend 2      health checks ◄── LB
                    └──────────────┘      └─► backend 3 ✗ (removed)
```

### Layer 4 vs Layer 7

| | **L4** (transport) | **L7** (application) |
|---|---|---|
| Sees | IPs, ports, TCP/UDP | Full HTTP: method, path, headers, cookies, body |
| Balances | **Connections** | **Requests** |
| Routing | By port or IP | By path, host, header, cookie, gRPC method |
| TLS | Passed through (or terminated, on some LBs) | Terminated; can re-encrypt |
| Features | Very fast, protocol-agnostic (databases, MQTT, any TCP) | Retries, rewrites, auth, rate limiting, compression, caching, observability per request |
| Cost | Cheap, millions of connections | More CPU per request; another TLS hop |
| Examples | AWS NLB, GCP TCP/UDP LB, HAProxy `mode tcp`, kube-proxy (iptables/IPVS), Maglev, LVS | AWS ALB, GCP HTTP(S) LB, Envoy, NGINX, HAProxy `mode http`, Traefik, ingress controllers |

Common layering: **DNS / anycast** across regions → **L4** at the edge (absorbs connection floods, keeps a static IP) → **L7** in each region or cluster (routing, retries) → services, often with client-side or sidecar balancing inside.

### Deployment models

| Model | Where balancing happens | Examples |
|---|---|---|
| Hardware / appliance | Dedicated box | F5 BIG-IP, Citrix ADC |
| Software / managed | Proxy tier or cloud service | NGINX, HAProxy, Envoy, ALB/NLB |
| **Client-side** | Inside the caller, from a list it gets from discovery | Spring Cloud LoadBalancer, gRPC `round_robin`, Ribbon (legacy) |
| **Sidecar / mesh** | A proxy next to every service instance | Istio/Envoy, Linkerd |

## 2. Why It Matters for an Architect

- **The algorithm decides tail latency.** One slow backend behind round robin can wreck p99 for everyone (scenario 1).
- **Health checking decides availability.** How fast you stop sending traffic to a dead instance, and how sure you are before you do.
- **L4 vs L7** decides what you can route on, whether long-lived HTTP/2 and gRPC connections spread evenly, and where TLS ends.
- **The LB is itself a single point of failure** unless it is redundant (active-active pairs, a managed multi-AZ service, anycast).
- **Statefulness leaks through:** session affinity, connection draining during deploys, WebSocket connections, slow start for cold JVMs.

## 3. Scenario: Algorithms vs One Degraded Backend

[`LoadSimulator`](src/main/java/com/sysdesign/lb/sim/LoadSimulator.java) is a discrete-event simulation: five backends with 4 workers each. Four serve in 20 ms on average; one is degraded (100 ms: GC pressure, a noisy neighbour, a bad disk). The load is 600 req/s against roughly 840 req/s of total capacity. The algorithms are in [`Strategy`](src/main/java/com/sysdesign/lb/algorithms/Strategy.java).

```
strategy                    mean       p50        p99    share to slow
round robin              20680 ms      21 ms   194505 ms            20.0%
random                   20990 ms      24 ms   197224 ms            20.2%
least connections           25 ms      15 ms      173 ms             5.1%
power of two choices        32 ms      18 ms      293 ms             6.5%
least response time         25 ms      18 ms      107 ms             0.9%
```

- Round robin and random are **load-blind**. The slow backend gets 20% (120 req/s) against a capacity of 40 req/s, so its queue grows without bound. The median looks fine, but p99 is over three minutes. In production this shows up as timeouts and retries that make things worse.
- **Least connections** uses in-flight count as a free signal of slowness: a slow backend piles up work, so it gets less.
- **Power of two choices (P2C)** samples two random backends and takes the less loaded. It is almost as good, needs no global scan, and works well with many independent balancers (each sidecar has its own partial view). Envoy and Linkerd default to it.
- **Least response time** (EWMA latency × queue) reacts to speed directly. This is the idea behind Finagle/Linkerd's "peak EWMA".

| Algorithm | Use when | Watch out |
|---|---|---|
| Round robin | Identical backends, short uniform requests | Ignores load |
| Weighted round robin | Mixed instance sizes, canary at 5% | Weights are static |
| Least connections | Variable request cost, long requests, WebSockets | Needs accurate counts; a new node gets swamped (use slow start) |
| Power of two choices | Many LBs or sidecars, large pools | Slightly worse than a perfect global least-conn |
| Least response time / EWMA | Heterogeneous or degrading backends | Needs latency feedback; can herd onto a node that fails fast |
| IP hash / consistent hash | Affinity, cache locality | Uneven with few clients; see [Consistent Hashing](../consistent-hashing) |

## 4. Scenario: Smooth Weighted Round Robin

```
a a b a c a a a a b a c a a   (interleaved, not a burst of five a's)
```

NGINX's smooth algorithm: each pick adds every backend's weight to its running total, picks the largest, then subtracts the sum of weights from the winner. Weights are respected without sending bursts to one backend. Typical uses are a canary (`new: 1, old: 19`) and mixed instance sizes.

## 5. Scenario: IP Hash with Few Clients

```
requests per backend: {b1=0, b2=6062, b3=0, b4=0, b5=2938}
adding a 6th backend re-maps 84% of 10,000 client IPs (sessions lost); see consistent-hashing
```

Hashing gives stickiness, but:
- **Skew:** few distinct clients (corporate NATs, mobile carrier gateways, one big partner) means few distinct hashes. Three offices here used only two of five backends.
- **Re-mapping:** `hash mod N` moves most clients when N changes. Consistent hashing fixes that.
- Prefer **stateless backends**, or cookie-based affinity at L7 (`AWSALB` cookie, Envoy `hash_policy` on a cookie), over IP hash.

## 6. Scenario: Health Checks

[`HealthChecker`](src/main/java/com/sysdesign/lb/health/HealthChecker.java):

```
ok->up  FAIL->up  ok->up  FAIL->up  FAIL->up  FAIL->DOWN  ok->DOWN  FAIL->DOWN  ok->DOWN  ok->up
worst-case detection, 10 s interval, 2 s timeout, fall 3: 32 s
slow start weight (100) over a 60 s window:  t=0s:1  t=15s:25  t=30s:50  t=45s:75  t=60s:100
```

| Kind | How | Strength |
|---|---|---|
| **Active** | LB probes `GET /health` every N seconds | Finds dead instances even with no traffic |
| **Passive** (outlier detection) | LB watches real responses: N consecutive 5xx or timeouts → eject for a while | Reacts within a few requests; no extra probes |

Both together is the norm (Envoy, Istio). Design rules:
- **Rise/fall thresholds** prevent flapping on one lost probe.
- **Detection time** = fall × interval + timeout. 32 s is a long time at 10k req/s, which is why passive detection matters.
- **What should `/health` check?** For LB routing use **readiness**: can this instance serve now (started, warmed, required dependencies reachable)? Don't fail readiness for a dependency every instance shares, such as the database. If the DB is down, every instance fails its check together and the LB has nowhere to send traffic. Many LBs then "fail open".
- **Slow start:** a freshly started JVM is slow (JIT, empty caches, cold connection pools). Ramp its weight instead of giving it a full share, especially with least-connections, which would otherwise flood the new empty node.
- **Connection draining** (deregistration delay): when removing an instance, stop new requests but let in-flight ones finish (ALB default 300 s; set it to your longest request).

## 7. Scenario: L4 Balances Connections, Not Requests

[`TcpLoadBalancer`](src/main/java/com/sysdesign/lb/l4/TcpLoadBalancer.java) is a real TCP balancer: it accepts a connection, picks a backend round robin, and splices bytes both ways.

```
1 client, keep-alive, 30 requests  -> a=30 b=0 c=0
+30 clients, one request each      -> a=40 b=10 c=10
An L7 balancer parses HTTP and spreads requests even on one connection (see reverse-proxy).
```

An L4 balancer decides once per connection. With keep-alive, HTTP/2 or gRPC, a client sends everything down one long-lived connection, so a few clients can pin all traffic to a few backends, and new backends added by autoscaling get nothing. Fixes: L7 balancing, client-side balancing, or limiting connection age so clients reconnect (see [gRPC](../../02-networking-and-apis/grpc)).

## 8. High Availability of the Load Balancer Itself

- **Managed LBs** (ALB, NLB, GCP LB) are multi-AZ and scale themselves. Pre-warm or load test them before huge spikes.
- **Self-hosted:** an active-passive pair sharing a virtual IP (keepalived/VRRP), or active-active behind ECMP routing or DNS.
- **Big scale:** Google Maglev and Facebook Katran are L4 balancers on commodity servers using ECMP and consistent hashing, so any LB node can handle any packet.
- **Cross-zone balancing:** spread traffic evenly across all zones' backends (costs cross-AZ data transfer) or keep it zone-local (cheaper and faster, but uneven if zones are unbalanced).

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Layer | L4: fast, any protocol, static IPs, TLS pass-through | L7: content routing, per-request balancing, retries, observability |
| Placement | Central LB: simple clients, one more hop | Client-side / sidecar: no hop, per-request, more moving parts |
| Algorithm | Round robin: predictable, simple | Least-conn / P2C / EWMA: resilient to slow or uneven backends |
| Affinity | Sticky sessions: works with stateful apps | Stateless: even load, painless scaling and deploys |
| Health checking | Aggressive (short interval, low fall): fast detection | Conservative: fewer false positives, less probe load |
| TLS | Terminate at LB: offload, inspection | Pass through: end-to-end encryption, no L7 features |

## 10. Anti-patterns

- **Round robin in front of uneven backends** (mixed instance types, noisy neighbours, GC pauses).
- **Health checks that only test "process is up"** (`return 200`) or that check shared dependencies (DB), which takes out the whole fleet at once.
- **No connection draining,** so every deploy drops in-flight requests.
- **Sticky sessions to paper over server-side state:** uneven load, lost sessions on failure, hard scale-down.
- **L4 balancing for gRPC or HTTP/2** without client-side balancing.
- **Retrying at every layer** (client, LB, mesh, service). Retries multiply: 3 × 3 × 3 = 27 attempts. Retry at one layer, with budgets.
- **A single self-hosted LB instance.** The thing that removes single points of failure becomes one.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Client-side LB | **Spring Cloud LoadBalancer** (`@LoadBalanced RestClient.Builder` / `WebClient.Builder`); round robin and random built in; custom `ReactorServiceInstanceLoadBalancer` for least-conn/P2C |
| Health endpoints | Spring Boot Actuator `/actuator/health/readiness` and `/liveness` (`management.endpoint.health.probes.enabled=true`) |
| Graceful shutdown | `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase=30s` |
| gRPC | `round_robin` / `pick_first` policies, xDS for Envoy-managed weights |
| Proxies | Envoy (`LEAST_REQUEST` = P2C), NGINX (`least_conn`, `random two least_conn`, `slow_start`), HAProxy (`balance leastconn`, `slowstart`) |
| Kubernetes | Service (kube-proxy, L4), Ingress / Gateway API (L7), `readinessProbe`, `preStop` hook for draining |
| Cloud | AWS ALB/NLB target groups (health check, deregistration delay, slow start, least outstanding requests), GCP/Azure equivalents |

## 12. Design Checklist

- [ ] L4 vs L7 chosen per traffic type; TLS termination point documented
- [ ] Load-aware algorithm (least-requests / P2C) where backends vary
- [ ] Active + passive health checks; readiness endpoint designed (no shared dependencies)
- [ ] Detection time known (fall × interval + timeout) and acceptable
- [ ] Slow start for cold JVMs; connection draining set to the longest request
- [ ] Graceful shutdown in the app (stop accepting → finish in-flight → exit)
- [ ] The LB tier itself is redundant across zones
- [ ] Retries at one layer only, with budgets
- [ ] Long-lived connections (HTTP/2, gRPC, WebSocket) balanced per request or with max connection age

## 13. Code Examples

| Package | Scenario |
|---|---|
| [`algorithms`](src/main/java/com/sysdesign/lb/algorithms) | Round robin, smooth weighted RR, random, least connections, power of two choices, least response time (EWMA), IP hash |
| [`sim`](src/main/java/com/sysdesign/lb/sim) | Discrete-event simulation with worker pools, queues and a degraded backend |
| [`health`](src/main/java/com/sysdesign/lb/health) | Rise/fall health checks, detection time, slow start |
| [`l4`](src/main/java/com/sysdesign/lb/l4) | Real TCP load balancer and named HTTP backends showing connection pinning |

### Run it

From `03-load-balancing-and-proxies/`:

```bash
mvn test -pl load-balancers
java -cp load-balancers/target/classes com.sysdesign.lb.LoadBalancerDemo
```

---

## 14. Interview Questions

1. **L4 vs L7 load balancing?**
   L4 balances TCP/UDP connections by IP and port, is fast and protocol-agnostic. L7 understands HTTP, balances per request, and routes by path, host or header, adding retries, TLS termination and observability at higher CPU cost.

2. **Which algorithm would you choose and why?**
   Least outstanding requests or power of two choices for most HTTP services, because they adapt to slow or uneven backends. Round robin only for uniform backends and requests. Consistent hashing when you need affinity (caches).

3. **What is the power of two choices?**
   Pick two backends at random and send to the less loaded. It gives exponentially better maximum load than random, needs no global state, and works when many balancers have partial views.

4. **How do health checks work and what should they check?**
   Active probes with rise/fall thresholds plus passive outlier detection on real traffic. Check readiness to serve, not shared dependencies, so a DB outage doesn't remove every instance.

5. **How do you deploy without dropping requests?**
   Readiness fails or deregister first → LB drains (stops new requests, waits for in-flight) → app shuts down gracefully → new instance warms up with slow start before full traffic.

6. **Why might gRPC traffic be unevenly balanced?**
   HTTP/2 multiplexes requests on long-lived connections and L4 balances connections. Use L7 or client-side per-request balancing and a max connection age.

7. **Sticky sessions: pros and cons?**
   They keep server-side session state working, but give uneven load, lose sessions when an instance fails, and make scale-down and deploys painful. Prefer stateless services with external session storage.

8. **How do you make the load balancer itself highly available?**
   A managed multi-AZ LB, or redundant LB nodes with VRRP/keepalived, ECMP or anycast, and DNS across regions. Large systems use consistent hashing so any LB node can serve any flow (Maglev).

9. **A backend gets far more traffic after it restarts. Why?**
   Least-connections sends everything to the empty node, which is also cold (JIT, caches). Use slow start and warm-up.

10. **Client-side vs server-side load balancing?**
    Client-side: no extra hop, per-request decisions, but logic in every client and language. Server-side: simple clients, central control, but an extra hop and a component to scale. A service mesh gives client-side behavior without library code.

---

## 15. References

- NGINX docs, *HTTP Load Balancing* (smooth weighted round robin, `least_conn`, `random two`, `slow_start`)
- Envoy docs, *Load balancing* (least request / P2C, outlier detection, panic threshold)
- Michael Mitzenmacher, *The Power of Two Choices in Randomized Load Balancing*
- Google, *Maglev: A Fast and Reliable Software Network Load Balancer* (NSDI 2016)
- AWS docs, *Elastic Load Balancing* (target group health checks, deregistration delay, slow start)
- Spring Cloud LoadBalancer reference
