# Module 03 – Load Balancing and Proxies

How traffic gets from a client to a healthy instance: which instance gets each request (load balancing), what sits in front of the services (reverse proxies and gateways), how keys stay on the same node while nodes come and go (consistent hashing), and how callers find instances at all (service discovery). Each topic has detailed notes (`README.md`) and runnable Java 21 examples with JUnit 5 tests.

The examples use only the JDK: a real TCP load balancer and a real HTTP reverse proxy on localhost, a discrete-event simulation for comparing algorithms, and simulated clocks for discovery timing. Each README maps the code to the production tools (Envoy, NGINX, HAProxy, cloud LBs, Spring Cloud Gateway, Spring Cloud LoadBalancer, Eureka, Consul, Kubernetes).

| # | Topic | What you'll be able to do | Demo class |
|---|---|---|---|
| 1 | [Load Balancers](load-balancers) | Choose L4 vs L7, pick an algorithm that survives a slow backend, design health checks, slow start and draining | `com.sysdesign.lb.LoadBalancerDemo` |
| 2 | [Reverse Proxy](reverse-proxy) | Route, rewrite and secure traffic at the edge; handle forwarded headers, caching, rate limits, retries, 502/504 | `com.sysdesign.proxy.ProxyDemo` |
| 3 | [Consistent Hashing](consistent-hashing) | Place keys so scaling moves ~1/N of them; tune virtual nodes; use bounded loads, weights and replicas | `com.sysdesign.hashing.HashingDemo` |
| 4 | [Service Discovery](service-discovery) | Compare client- and server-side discovery, size failure-detection windows, shut down without errors, reason about partitions | `com.sysdesign.discovery.DiscoveryDemo` |

**Suggested order:** 1 → 2 → 4 → 3. Load balancers and proxies are the traffic path, discovery tells them where instances are, and consistent hashing is the technique behind affinity, caches and partitioning (it comes back in Modules 04 and 05).

## How the pieces fit

```
client ─► DNS / anycast ─► L4 LB ─► reverse proxy / API gateway (L7) ─► service instances
                                         │                                 ▲
                                         └── asks ──► service discovery ◄──┘ register / health
                     (affinity and sharding use consistent hashing to choose the instance)
```

## Build and run

Requires JDK 21+ and Maven 3.9+. From this folder:

```bash
mvn test                                   # build all four topics and run every test
mvn test -pl reverse-proxy                 # one topic only
java -cp load-balancers/target/classes com.sysdesign.lb.LoadBalancerDemo
```

Swap in any topic folder and demo class from the table above. Servers bind to random free ports on `127.0.0.1`.

## Layout

```
03-load-balancing-and-proxies/
├── pom.xml                         # parent: Java 21, JUnit 5
└── <topic>/
    ├── README.md                   # notes: concept, scenarios, trade-offs, interview Q&A
    ├── pom.xml
    └── src/
        ├── main/java/com/sysdesign/<topic>/   # one package per scenario + a *Demo runner
        └── test/java/com/sysdesign/<topic>/   # JUnit tests for every scenario
```
