# Load Balancing

## 1. What is the concept?

Distributing requests across instances of a service according to an algorithm and health information.

## 2. Why is it required?

Instances differ in load, warm-up and health. Even distribution of *requests* is not even distribution of *work*.

## 3. Business problem it solves

It turns extra instances into real capacity and hides the loss of one from customers.

## 4. Architecture and design

| Algorithm | Use when | Weakness |
|---|---|---|
| Round robin | Uniform, short requests | Ignores slow instances |
| Weighted | Mixed instance sizes, canary | Static |
| Least connections | Variable duration | Favours a fast-failing instance |
| Power of two choices | Large pools | Approximate |
| Consistent hashing | Cache affinity | Uneven with hot keys |

Balancing exists at two points: load balancer to gateway, and gateway to service.

## 5. How it works internally

Spring Cloud Gateway uses Spring Cloud LoadBalancer for `lb://service` URIs, with round robin by default. Kong balances over an *upstream* with weighted *targets*. APISIX upstreams offer `roundrobin`, `chash`, `ewma` and `least_conn`. Traefik balances over the containers it discovers.

**Active** checks probe an endpoint and can find recovery. **Passive** checks watch real traffic and react immediately but cannot detect recovery alone. Use both where available.

## 6. Real-world enterprise example

A retailer used least connections. One instance with a bad configuration returned 500 within 2 ms, always had the fewest connections, and attracted most of the traffic. Passive health checks that eject on consecutive 5xx resolved it.

## 7. Architecture diagram

```mermaid
flowchart LR
  G["Gateway"] -->|"weight 2"| A["Instance A, 4 vCPU"]
  G -->|"weight 1"| B["Instance B, 2 vCPU"]
  G -.->|"ejected by health check"| C["Instance C, failing"]
  H["Active probe"] -.-> A & B & C
```

## 8. Advantages and disadvantages

**Advantages**

- Uses capacity well and masks instance failure
- Weights enable gradual rollout

**Disadvantages**

- Each balancer sees only its own share of traffic
- Affinity reduces balance

## 9. Design considerations

- Ramp new JVM instances slowly, since cold instances are slow.
- Limit ejection, so a shared dependency failure does not remove every instance.
- Keep services stateless and avoid sticky sessions.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Health check only on TCP | A hung application still accepts connections; check HTTP readiness |
| Deep health checks | A shared database blip ejects all instances |
| Sticky sessions for in-memory state | Lost sessions at each deployment |

## 11. When to use and when not to use

**Good fit**

- Always, with two or more instances
- Consistent hashing for local caches

**Poor fit or caution**

- Client-side balancing on top of a Kubernetes Service without reason

## 12. Related practical labs

- [Lab 06 – Apache APISIX](../../labs/06-apisix-api-gateway/README.md)
- [Lab 07 – Traefik Proxy](../../labs/07-traefik-api-gateway/README.md)
- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)

## 13. Interview questions

1. **Why can least connections be dangerous?**<br/>Fast failures look like free capacity.
2. **Active or passive health checks?**<br/>Passive reacts at once, active finds recovery; combine them.
3. **What happens when all instances are unhealthy?**<br/>Decide explicitly: fail fast, or send to all ("panic mode") on the theory that the check is wrong.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
