# Service Discovery

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

In a dynamic environment (autoscaling groups, containers, Kubernetes pods) service instances come and go and their IPs change all the time. **Service discovery** answers "where are the healthy instances of `orders` right now?" without hardcoded addresses.

It has three parts:
1. **Registration:** instances get into the registry (self-registration by the app, or third-party registration by the platform).
2. **Health / liveness:** the registry learns when instances die (heartbeats/leases, or health checks).
3. **Lookup:** callers get the current list (client-side), or a router does it for them (server-side).

### Client-side vs server-side discovery

```
CLIENT-SIDE                                     SERVER-SIDE
┌────────┐  1. get instances  ┌──────────┐      ┌────────┐      ┌──────────────┐  lookup  ┌──────────┐
│ caller │ ─────────────────► │ registry │      │ caller │ ───► │ LB / router  │ ───────► │ registry │
│ + LB   │ ◄───────────────── │ (Eureka, │      └────────┘      │ (ALB, k8s    │          └──────────┘
└───┬────┘   cached list      │  Consul) │                      │  Service,    │
    │ 2. call directly        └──────────┘                      │  Envoy)      │
    ▼                                                           └──────┬───────┘
 instance                                                              ▼ instance
```

| | Client-side | Server-side |
|---|---|---|
| Who balances | The caller's library (Spring Cloud LoadBalancer, gRPC) | A load balancer / proxy / kube-proxy |
| Hops | Direct to the instance | One extra hop (unless it's a sidecar) |
| Smartness | Per-request choices, zone awareness, retries in the client | Centralized |
| Cost | A discovery client in every language | The LB tier to run and scale |
| Examples | Netflix Eureka + Ribbon (legacy) / Spring Cloud LoadBalancer, Consul + client, gRPC xDS | Kubernetes Service, AWS ALB + target groups, Consul + Envoy, service mesh |

### Registration styles

| Style | How | Examples |
|---|---|---|
| **Self-registration** | The app registers itself and heartbeats | Eureka client, Consul agent API |
| **Third-party registration** | The platform registers instances it starts, based on health/readiness | Kubernetes (EndpointSlices from Pod readiness), ECS + Cloud Map, Consul catalog sync, Nomad |

Kubernetes made third-party registration the default: you don't register anything. A Pod that passes its **readiness probe** appears in the Service's EndpointSlice, and callers use DNS (`orders.default.svc.cluster.local`) → ClusterIP → kube-proxy balances (server-side), or a **headless** Service for client-side balancing.

## 2. Why It Matters for an Architect

- **Every deploy, scale event and crash is a discovery event.** How fast and how correctly the system notices decides whether users see errors.
- **The registry is critical infrastructure.** If it is down or partitioned, new services can't find each other. Design for its failure (cached copies, self-preservation, multi-node consensus).
- **Consistency vs availability (CAP):** Eureka is AP (keeps serving possibly stale data during partitions). Consul, etcd and ZooKeeper are CP (Raft/ZAB quorum; the minority side refuses writes). Each fails differently.
- **It is the basis of** load balancing, failover, blue-green and canary routing, multi-region routing, and the service mesh control plane.

## 3. Scenario: Registration, Status and Leases

[`ServiceRegistry`](src/main/java/com/sysdesign/discovery/registry/ServiceRegistry.java) and [`DiscoveryClient`](src/main/java/com/sysdesign/discovery/client/DiscoveryClient.java):

```
  event: REGISTER orders-1 UP
  event: REGISTER orders-2 STARTING
client sees: [orders-1]  (orders-2 is still warming up)
  event: STATUS orders-2 UP
client sees: [orders-1, orders-2]
  event: STATUS orders-1 OUT_OF_SERVICE
client sees: [orders-2]  (orders-1 taken out for maintenance, still registered)
  event: EVICT orders-1
after 100 s, orders-2 renewed, orders-1 did not -> evicted: [orders-1], version 5
unknown instance heartbeats -> false (it must re-register)
```

- **Status** separates "registered" from "should get traffic": `STARTING` (warming up), `UP`, `OUT_OF_SERVICE` (manual or drain), `DOWN`. Only `UP` instances are returned. This is the same idea as Kubernetes readiness.
- **Lease + heartbeat:** an instance that stops renewing is evicted after the lease (Eureka: 90 s). Consul uses TTL checks or active health checks. ZooKeeper and etcd use ephemeral nodes or leases tied to the client session.
- **Watches / versioning:** the registry version changes on every event, so clients fetch deltas or long-poll (Consul blocking queries, etcd watch, Kubernetes watch) instead of re-downloading everything.

## 4. Scenario: An Instance Crashes

[`DiscoverySimulation`](src/main/java/com/sysdesign/discovery/sim/DiscoverySimulation.java): 3 instances, 10 calls/s for 10 minutes. `orders-2` dies at t=125 s, just after a client refresh, which is the unlucky case.

```
Eureka defaults, no retry          failed calls   387 of 6000, failed attempts   387, errors for 116 s
Eureka defaults, retry next        failed calls     0 of 6000, failed attempts   580, errors for   0 s
tuned (15/5/5/5 s), no retry       failed calls    54 of 6000, failed attempts    54, errors for  16 s
tuned (15/5/5/5 s), retry next     failed calls     0 of 6000, failed attempts    80, errors for   0 s
```

A crash is only noticed after **lease expiry + eviction interval + client refresh** (plus heartbeat phase). With Eureka's defaults that can be 2–3 minutes, and a third of calls fail during that time. Two fixes, best used together:

1. **Shorter timers** cut the window to ~16 s, at the cost of more heartbeat traffic and registry load (and more false evictions on GC pauses).
2. **Client-side retry on another instance** for connection failures hides it from callers entirely. A refused connection never reached the server, so it is safe to retry even for non-idempotent calls. Add **passive outlier ejection** (stop trying an instance after N consecutive failures; see [Load Balancers](../load-balancers)) so the wasted attempts stop too.

## 5. Scenario: Graceful Shutdown

Same setup, but `orders-2` shuts down cleanly at t=125 s: it deregisters first, keeps serving for a drain period, then exits.

```
exit immediately                   failed calls    87 of 6000, failed attempts    87, errors for  26 s
drain 10 s                         failed calls    53 of 6000, failed attempts    53, errors for  16 s
drain 35 s (> client refresh)      failed calls     0 of 6000, failed attempts     0, errors for   0 s
```

Deregistering is not enough: clients act on **cached** lists for up to their refresh interval. The instance must keep serving until every client has had time to refresh. **Drain longer than the slowest client's cache.** This is exactly why Kubernetes deployments add a `preStop` sleep (5–15 s): it covers the time for the EndpointSlice change to reach every kube-proxy, ingress and mesh sidecar.

Shutdown sequence:
1. Mark not ready / `OUT_OF_SERVICE` / deregister.
2. Wait for propagation (preStop sleep ≥ discovery propagation time).
3. Stop accepting new connections; finish in-flight requests (Spring `server.shutdown=graceful`).
4. Exit.

## 6. Scenario: Self-Preservation During a Partition

```
self-preservation off -> registry lists [orders-1]  (2 healthy instances lost)
self-preservation on  -> registry lists [orders-1, orders-2, orders-3]  (stale entries kept: better than sending all traffic to one node)
```

When many leases expire **at once**, the likely cause is that the registry lost contact with the instances (a network partition), not that they all died. Evicting them would send all traffic to the few instances the registry can still see. Eureka then enters **self-preservation**: if renewals fall below 85% of the expected rate, it stops evicting. This is an availability-first choice: it keeps possibly stale data instead of possibly removing healthy capacity. Clients must still handle calls to dead instances (retry and outlier detection), because some of the kept entries may really be dead.

CP registries (Consul, etcd, ZooKeeper) do the opposite on the minority side: they refuse to serve or accept registrations without a quorum. Clients then rely on their last cached copy.

## 7. Discovery Systems Compared

| System | Model | Consistency | Health | Notes |
|---|---|---|---|---|
| **Kubernetes** (EndpointSlices + DNS) | Third-party, server-side (kube-proxy) or headless | etcd (CP) behind the API server | Readiness probes | Default on k8s; DNS TTLs and caches matter; Endpoints watched by meshes and ingresses |
| **Eureka** | Self-registration, client-side | AP (peer replication, eventual) | Heartbeats + leases | Netflix OSS, Spring Cloud Netflix; simple; tunable timers; self-preservation |
| **Consul** | Agent-based, DNS or HTTP API, client- or server-side | CP (Raft) for the catalog | Agent runs HTTP/TCP/script/TTL checks | Also KV store and service mesh (Connect); multi-datacenter |
| **etcd / ZooKeeper** | Building blocks: leases, ephemeral nodes, watches | CP | Session/lease liveness | Used to build discovery and leader election |
| **AWS Cloud Map / ECS Service Connect** | Third-party | Managed | Route 53 health checks / ECS health | DNS or API lookup |
| **DNS (SRV/A records)** | Universal, server-side-ish | Eventual (TTLs) | External health checks | See [DNS](../../02-networking-and-apis/dns) for caching issues |

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Lookup | Client-side: no extra hop, smart per-request choices | Server-side: simple clients, polyglot, central control |
| Registration | Self-registration: works anywhere | Platform registration (k8s): no app code, tied to the platform's health model |
| Registry consistency | AP (Eureka): available during partitions, may be stale | CP (Consul/etcd): accurate, minority side unavailable |
| Timers | Short leases and refresh: fast detection | Long: less load, fewer false evictions (GC pauses, network blips) |
| Freshness | Push (watches, xDS): seconds | Pull (polling): simple, staleness up to the interval |

## 9. Anti-patterns

- **Hardcoded IPs or host lists** in configuration.
- **Shutting down without draining:** deregister-and-exit still fails calls for a client refresh interval.
- **Discovery without client retries or outlier detection,** so every crash becomes minutes of errors.
- **The registry as a single node,** or every service failing at startup if the registry is unreachable. Cache the last known list and start anyway.
- **Readiness = liveness**, or health checks that test shared dependencies (see [Load Balancers](../load-balancers)).
- **Running Eureka/Consul on Kubernetes "because we always did".** It duplicates the platform's own discovery. Pick one source of truth.
- **Ignoring DNS caching** in JVMs and sidecars when discovery is DNS-based.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Abstraction | Spring Cloud Commons `DiscoveryClient`, `ReactiveDiscoveryClient` |
| Registries | Spring Cloud Netflix Eureka (server + client), Spring Cloud Consul, Spring Cloud Zookeeper, **Spring Cloud Kubernetes** (`DiscoveryClient` over the k8s API) |
| Client-side LB | Spring Cloud LoadBalancer with `@LoadBalanced` `RestClient.Builder` / `WebClient.Builder` (`http://orders/api/...`), health-check and zone-preference instance suppliers, retry |
| Eureka tuning | `eureka.instance.lease-renewal-interval-in-seconds`, `lease-expiration-duration-in-seconds`, `eureka.client.registry-fetch-interval-seconds`, `eureka.server.eviction-interval-timer-in-ms`, `enable-self-preservation` |
| Health / status | Actuator health, readiness/liveness groups; Eureka status mapped from Actuator health |
| Graceful shutdown | `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase`, Kubernetes `preStop` hook |
| gRPC | `dns:///` and `xds:///` target schemes, `round_robin` |

## 11. Design Checklist

- [ ] One source of truth for discovery (the platform's, or one registry)
- [ ] Registration tied to readiness: instances get traffic only when they can serve it
- [ ] Crash detection time known (lease + eviction + client refresh) and acceptable
- [ ] Clients retry connection failures on another instance and eject failing ones
- [ ] Graceful shutdown: deregister → drain ≥ propagation time → finish in-flight → exit
- [ ] Registry is highly available; clients cache the last known list and survive registry outages
- [ ] Behavior under partition understood (AP vs CP registry)
- [ ] Discovery events (register, evict, self-preservation) are monitored and alerted

## 12. Code Examples

| Package | Scenario |
|---|---|
| [`registry`](src/main/java/com/sysdesign/discovery/registry) | Registration, status, heartbeats, leases, eviction, self-preservation, watches and versions |
| [`client`](src/main/java/com/sysdesign/discovery/client) | Client-side discovery with a cached list, refresh interval, round robin and retry on another instance |
| [`sim`](src/main/java/com/sysdesign/discovery/sim) | Second-by-second simulation of crashes and graceful shutdowns with Eureka-default and tuned timers |

### Run it

From `03-load-balancing-and-proxies/`:

```bash
mvn test -pl service-discovery
java -cp service-discovery/target/classes com.sysdesign.discovery.DiscoveryDemo
```

---

## 13. Interview Questions

1. **What is service discovery and why do microservices need it?**
   A dynamic, health-aware registry of service locations. Instances autoscale, move and fail, so static addresses don't work.

2. **Client-side vs server-side discovery?**
   Client-side: the caller looks up instances and balances itself (no extra hop, a library per language). Server-side: a router or LB does the lookup (simple clients, extra hop). Kubernetes Services are server-side; Eureka + Spring Cloud LoadBalancer is client-side.

3. **How does Kubernetes do service discovery?**
   Pods passing readiness are added to EndpointSlices by the control plane. CoreDNS resolves the Service name to a ClusterIP (or to pod IPs for headless Services), and kube-proxy or a mesh balances across the endpoints.

4. **How long until callers stop calling a crashed instance?**
   Lease expiry + eviction interval + client cache refresh (+ DNS or proxy propagation). With Eureka defaults that is minutes. Shorten the timers and add client retries and outlier ejection.

5. **How do you shut down an instance without errors?**
   Mark not ready / deregister, wait longer than the propagation and client-cache time (preStop sleep), stop accepting new requests, finish in-flight work, exit.

6. **What is Eureka's self-preservation mode?**
   When too many leases expire at once (renewals below 85% of expected), Eureka assumes a network problem and stops evicting, preferring stale entries to losing healthy capacity. It is an AP choice.

7. **Eureka vs Consul vs etcd for discovery?**
   Eureka: AP, simple, Java-centric. Consul: CP catalog with Raft, rich health checks, DNS interface, KV and mesh. etcd/ZooKeeper: CP building blocks (leases, watches) that power Kubernetes and Kafka (older versions).

8. **What happens if the registry goes down?**
   Well-designed clients keep using their cached instance lists and keep working. New instances can't be discovered, and dead ones aren't removed, so client retries and outlier detection matter more.

9. **Self-registration vs third-party registration?**
   Self: the app registers and heartbeats (portable, but in-app code). Third-party: the platform registers based on health (no app code, consistent, tied to the platform).

10. **How does a service mesh change discovery?**
    The control plane (istiod, Linkerd destination) watches the platform's endpoints and pushes them to sidecars (xDS). Sidecars do client-side balancing, retries and outlier detection without library code in the app.

---

## 14. References

- Chris Richardson, *Microservices Patterns*, ch. 3 (service discovery patterns); microservices.io *Client-side / Server-side discovery*, *Self / 3rd-party registration*
- Netflix Eureka wiki, *Understanding Eureka peer-to-peer communication* and self-preservation
- HashiCorp Consul docs, *Service discovery* and *Health checks*
- Kubernetes docs, *Service*, *EndpointSlices*, *Pod lifecycle* (readiness, preStop, termination)
- Spring Cloud Commons, Spring Cloud Netflix, Spring Cloud Kubernetes reference
- Learnk8s, *Graceful shutdown and zero downtime deployments in Kubernetes*
