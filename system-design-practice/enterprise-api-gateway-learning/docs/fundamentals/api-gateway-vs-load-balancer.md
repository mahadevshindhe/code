# API Gateway vs Load Balancer

## 1. What is the concept?

A load balancer chooses **which instance** of a service handles a connection or request. An API gateway chooses **which service** handles it and under **what policy**. They are layers, not alternatives.

## 2. Why is it required?

Gateways need load balancers in front of them to be highly available, and they act as load balancers for the services behind them. Confusing the two produces designs with a single gateway instance and no failover.

## 3. Business problem it solves

Clear separation lets the business scale and fail over the edge independently from the services, and avoids an outage where the "highly available" backend sits behind one gateway process.

## 4. Architecture and design

| Aspect | L4 load balancer | L7 load balancer | API gateway |
|---|---|---|---|
| Sees | IP, port | HTTP host, path, headers | HTTP plus consumer identity |
| Decides | Instance | Pool and instance | Service, policy, then instance |
| Adds | Very little latency | Low latency | Low latency plus policy cost |
| Fails by | Connection reset | 502/503/504 | Those plus 401/403/429 |

The usual enterprise chain is L4 or cloud LB, then two or more gateways, then service instances.

## 5. How it works internally

An L4 balancer pins a TCP connection to a target, so all HTTP/2 streams on that connection land on one gateway. Long-lived connections therefore cause imbalance after a scale-out: new gateways stay idle until clients reconnect. An L7 balancer picks a target per request and avoids that, at the cost of terminating TLS.

## 6. Real-world enterprise example

A retailer scaled gateways from 3 to 9 before a sale, yet three stayed at 90% CPU. The L4 balancer held long-lived HTTP/2 connections from the CDN. Setting a maximum connection age on the gateways forced periodic reconnection and evened the load.

## 7. Architecture diagram

```mermaid
flowchart LR
  C["Clients"] --> LB["L4 / cloud load balancer<br/>picks a gateway instance"]
  LB --> G1["Gateway 1"]
  LB --> G2["Gateway 2"]
  G1 --> S1["Order service A"]
  G1 --> S2["Order service B"]
  G2 --> S1
  G2 --> S2
```

## 8. Advantages and disadvantages

**Advantages**

- Layering lets each tier scale on its own signal
- The load balancer hides gateway deployments from clients

**Disadvantages**

- Two tiers of health checks and timeouts to align
- Source IP is lost unless PROXY protocol or forwarded headers are configured

## 9. Design considerations

- Timeouts should shrink inward: client > LB > gateway > service.
- LB idle timeout must be shorter than the gateway's keep-alive timeout, otherwise the LB reuses a connection the gateway is closing and clients see sporadic 502s.
- Health-check the gateway's readiness, not a backend through the gateway.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| LB health check goes through the gateway to a backend | One failing service removes every gateway from rotation; check the gateway only |
| Assuming more gateways means balanced load | Check connection longevity and balancing algorithm |
| Sticky sessions at the edge | Hides state in the gateway tier and breaks draining |

## 11. When to use and when not to use

**Good fit**

- Use only a load balancer when one service has many instances and no per-consumer policy
- Use both for any production gateway

**Poor fit or caution**

- Do not use a gateway to balance non-HTTP protocols unless it explicitly supports them
- Do not expose a gateway without redundancy in front of it

## 12. Related practical labs

- [Lab 01 – Spring Cloud Gateway](../../labs/01-spring-cloud-gateway/README.md)
- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)

## 13. Interview questions

1. **Can a gateway replace a load balancer?**<br/>For backend instances yes. For its own availability no, because something must route around a failed gateway.
2. **Why do 502s appear only under low traffic?**<br/>Idle connection reuse with mismatched keep-alive timeouts is a classic cause.
3. **Where do you terminate TLS?**<br/>At the outermost tier that needs L7 visibility, then re-encrypt to the gateway if the network is not trusted.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
