# Rate Limiting

## 1. What is the concept?

Rate limiting caps how many requests an identity may make in a period and rejects the excess with `429 Too Many Requests`.

## 2. Why is it required?

Capacity is finite and shared. Without limits, one faulty client loop consumes the capacity of everyone.

## 3. Business problem it solves

It protects availability, enforces commercial tiers (basic 10/s, premium 100/s) and slows abuse such as enumeration.

## 4. Architecture and design

| Algorithm | Behaviour | Cost | Note |
|---|---|---|---|
| Fixed window | Counter per period | Lowest | Up to twice the limit across a boundary |
| Sliding window log | Timestamp per request | High memory | Exact |
| Sliding window counter | Weighted previous window | Low | Good approximation |
| Token bucket | Refill rate plus burst | Low | Used by Spring Cloud Gateway and Traefik |
| Leaky bucket | Constant outflow | Low | Smooths, adds delay |

Choose the key first: consumer, user, tenant, then IP as a fallback for anonymous traffic.

## 5. How it works internally

Spring Cloud Gateway runs a Lua script in Redis. It reads tokens and last refill time, adds `elapsed × replenishRate` up to `burstCapacity`, then subtracts `requestedTokens` if available. Redis runs a script atomically, so concurrent gateways cannot both spend the last token.

Two defaults to know. If Redis is unreachable, the built-in limiter **allows** the request. If the key resolver returns nothing, the request is **denied** (403 by default).

## 6. Real-world enterprise example

A market-data firm sells three plans. The gateway resolves the plan from the client ID and picks a limit. A client that ignored 429s was contacted with evidence from the consumer-labelled metric, before other customers noticed.

## 7. Architecture diagram

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant R as Redis
  participant S as Service
  C->>G: Request
  G->>R: Run token bucket script for key client-42
  alt Token available
    R-->>G: allowed, 7 left
    G->>S: Forward
    S-->>C: 200 with X-RateLimit-Remaining 7
  else Bucket empty
    R-->>G: denied
    G-->>C: 429 with Retry-After
  end
```

## 8. Advantages and disadvantages

**Advantages**

- Protects shared capacity and enforces contracts
- Cheap relative to serving the request

**Disadvantages**

- Adds a store and a round trip
- Wrong keys punish innocent users behind NAT

## 9. Design considerations

- Publish limits and return remaining quota and `Retry-After`. The built-in Spring filter does not add `Retry-After`; Lab 03 specifies it.
- Set limits from measured capacity, with the sum of quotas considered against it.
- Roll out in report-only mode first where the product allows.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Per-instance limits with autoscaling | The effective limit is limit × instances; use a shared store |
| Counting before authentication by claimed ID | Anyone can exhaust another client's quota |
| Limiting without telling clients | They retry harder; return `Retry-After` |

## 11. When to use and when not to use

**Good fit**

- Any API with external or multi-tenant consumers
- Expensive endpoints such as search, login and export

**Poor fit or caution**

- Not a replacement for DDoS protection
- Not for controlling concurrency; use a bulkhead

## 12. Related practical labs

- [Lab 03 – Redis Rate Limiting](../../labs/03-redis-rate-limiting/README.md)
- [Lab 05 – Kong Gateway OSS](../../labs/05-kong-api-gateway/README.md)
- [Lab 06 – Apache APISIX](../../labs/06-apisix-api-gateway/README.md)

## 13. Interview questions

1. **Design a limiter for 10 gateways and 1 million clients.**<br/>Token bucket in Redis with an atomic script, per-client keys with TTL, cluster sharding by key, and a defined failure mode.
2. **Fail open or closed when Redis fails?**<br/>Open for ordinary quotas to protect availability; closed or with a local fallback for login and other abuse targets.
3. **Why does fixed window allow twice the limit?**<br/>A full quota at the end of one window can be followed immediately by a full quota in the next.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
