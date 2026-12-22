# Rate Limiting

> Status: DONE. Notes only, no runnable code.

## 1. Concept

**Rate limiting** restricts how many requests a client may make in a period of time. Requests above the limit are rejected (normally with HTTP `429 Too Many Requests`), delayed or given lower priority.

```mermaid
flowchart LR
    C["Client"] --> L{"Rate limiter<br/>key = client ID"}
    L -->|"within limit"| S["Service"]
    L -->|"over limit"| R["429 Too Many Requests<br/>Retry-After: 12"]
    L <-->|"counters"| ST[("Local memory<br/>or Redis")]
```

| Related term | Meaning |
|---|---|
| **Rate limiting** | Per-client rule: "100 requests per minute" |
| **Quota** | Long-term allowance, often commercial: "1 million calls per month" |
| **Throttling** | Slowing requests down instead of rejecting them |
| **Load shedding** | Rejecting work because *the server* is overloaded, whoever is calling |
| **Concurrency limiting** | Limiting requests *in progress* ([bulkhead](../retry-timeout-bulkhead)) |

Rate limiting enforces **fairness**. Load shedding ensures **survival**. A system usually needs both: 10,000 clients can overload it while each stays within its own limit.

## 2. Why It Matters for an Architect

- **Protection:** one buggy script or abusive client cannot take the service down for everyone.
- **Cost control:** caps usage of expensive resources such as SMS, LLM calls and third-party APIs.
- **Security:** slows password guessing and scraping. Volumetric DDoS must be stopped earlier, at the CDN or network edge.
- **Commercial tiers:** free, pro and enterprise plans.
- **It can block good users.** Badly chosen keys or limits cause incidents of their own, so the limits deserve the same care as any other requirement.

## 3. Algorithms

### Token bucket

A bucket holds up to `capacity` tokens and refills at a steady rate. Each request takes a token. No token means rejection.

```mermaid
flowchart LR
    R["Refill<br/>10 tokens/s"] --> B[("Bucket<br/>capacity 20")]
    Q["Request"] --> T{"Token<br/>available?"}
    B --> T
    T -->|"yes: take 1"| OK["Allow"]
    T -->|"no"| NO["429"]
```

Example: capacity 20, refill 10/s. A quiet client can burst 20 requests at once, then sustain 10/s. In any period of *T* seconds the maximum is 20 + 10 × *T*.

It needs only two values per client (tokens and last refill time), because the refill is calculated when a request arrives.

### Leaky bucket

Requests enter a queue that drains at a constant rate; a full queue rejects. It turns bursts into **smooth output**, which suits calling a third party with a strict limit. The price is queueing delay.

### Fixed window counter

Count requests per calendar minute. It is simple, but has a boundary problem:

```mermaid
flowchart LR
    subgraph W1["Window 12:00"]
        A["59 s: 100 requests ✔"]
    end
    subgraph W2["Window 12:01"]
        B["00 s: 100 requests ✔"]
    end
    A --- B
    B -.-> N["200 requests in about 1 second<br/>with a limit of 100 per minute"]
```

### Sliding window log

Store a timestamp for each request and count those within the last minute. It is exact, but memory grows with the limit.

### Sliding window counter

Keep counts for the current and previous fixed windows, and weight the previous one by how much of it still overlaps:

```
estimate = previous × (1 − elapsed fraction) + current
```

Example: limit 100, previous window 80, current window 30, and we are 25 % into the current window:
80 × 0.75 + 30 = **90**, so the request is allowed. It assumes the previous window's requests were evenly spread.

### Comparison

| Algorithm | Bursts | Accuracy | Memory per key | Good for |
|---|---|---|---|---|
| **Token bucket** | Allowed, up to capacity | Exact for its own rule | 2 values | Public APIs: the usual default |
| **Leaky bucket** | Smoothed | Exact output rate | Queue | Calling a limited third party |
| **Fixed window** | Up to 2× at the boundary | Low | 1 counter | Rough quotas, daily limits |
| **Sliding log** | Not allowed | Exact | 1 entry per request | Low limits, e.g. login attempts |
| **Sliding counter** | Almost none | Close estimate | 2 counters | Large scale "N per minute" rules |

## 4. Scenario: Where to Enforce

```mermaid
flowchart LR
    U["Internet"] --> CDN["CDN / WAF<br/>per IP: floods, bots"]
    CDN --> GW["API gateway<br/>per API key or user: plans"]
    GW --> S["Service<br/>per costly operation"]
    S --> OUT["Outbound limiter<br/>respect partner limits"]
    OUT --> X["Third-party API"]
```

| Layer | Knows | Best at |
|---|---|---|
| CDN / WAF | IP address, request pattern | Cheap rejection of large floods |
| [Gateway](../api-gateway-and-bff) | Authenticated client, route | Plans and general fairness |
| Service | Business meaning and cost | "5 password resets per hour per account" |
| Outbound client | The partner's contract | Not getting your own account blocked |

### Choosing the key

| Key | Problem |
|---|---|
| IP address | Offices and mobile networks share one IP; attackers rotate many. For IPv6, limit by prefix (/64), not single address |
| `X-Forwarded-For` | Forged easily unless you trust only your own proxies |
| User ID | Only available after authentication |
| API key / tenant | One busy user can use up the whole tenant's share, so add a per-user limit |
| Login attempts | Limit by account **and** by IP; by account alone lets an attacker lock users out |

## 5. Scenario: Limiting Across Many Instances

With a limit of 100/min and 5 gateway instances counting separately, a client can get up to 500/min.

```mermaid
sequenceDiagram
    participant C as Client
    participant G1 as Gateway 1
    participant G2 as Gateway 2
    participant R as Redis
    C->>G1: request
    G1->>R: run script: refill, check, take 1
    R-->>G1: allowed, 1 left
    C->>G2: request
    G2->>R: run script
    R-->>G2: allowed, 0 left
    C->>G1: request
    G1->>R: run script
    R-->>G1: denied, retry in 6 s
    G1-->>C: 429
```

**The race condition.** If instances do `GET`, compare, then `SET`, two of them can read "1 left" at the same time and both allow the request. The check and the update must be **one atomic step**, usually a Redis Lua script.

| Approach | Accuracy | Latency | If Redis is down |
|---|---|---|---|
| Central Redis per request | High | One round trip | Must choose: fail open or closed |
| Local limit = total ÷ instances | Poor with uneven balancing or autoscaling | None | Not affected |
| Local count, periodic sync | Slightly over the limit | Almost none | Continues with local data |
| Sticky routing by client key | High | None | Counts reset when an instance is lost |

**Fail open or fail closed?** Fail *open* (allow) for general API limits, since a counter outage should not become an API outage. Fail *closed* (reject), or fall back to a strict local limit, for login and expensive paid operations.

## 6. Scenario: Telling the Client

```http
HTTP/1.1 429 Too Many Requests
Retry-After: 12
Content-Type: application/problem+json

{
  "type": "https://api.example.com/problems/rate-limited",
  "title": "Rate limit exceeded",
  "status": 429,
  "detail": "Limit of 100 requests per minute reached. Try again in 12 seconds."
}
```

| Header | Status |
|---|---|
| `Retry-After` | Standard (RFC 9110). Always send it |
| `X-RateLimit-Limit`, `-Remaining`, `-Reset` | Common convention; the meaning of `Reset` differs between vendors |
| `RateLimit`, `RateLimit-Policy` | IETF Internet-Draft, not yet an RFC as of December 2026; field syntax has changed between versions |

Use **429** when the client exceeded *its* limit and **503** when the *server* is overloaded. Clients should wait for `Retry-After` and add [jitter](../retry-timeout-bulkhead), otherwise all of them return in the same second.

## 7. Scenario: Setting the Numbers

1. **Measure** normal usage per client, for example p99 = 40 requests/min.
2. **Find capacity** by load testing: 5,000 requests/s with a healthy p99.
3. **Set the limit** well above legitimate use, for example 120/min with a burst of 30.
4. **Check the total.** 10,000 clients × 2/s = 20,000/s, four times capacity. That is acceptable only because they are never all active at once. Load shedding covers the case when they are.
5. **Run in shadow mode:** log what *would* be rejected, and look at who is affected.
6. **Enforce, monitor and adjust.** Offer a process for raising a client's limit.

Weight requests by **cost** where they differ widely. A search might cost 10 tokens and a lookup 1. The same idea applies to [GraphQL](../../02-networking-and-apis/graphql) query cost and LLM token usage.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Token bucket vs sliding window | Burst-friendly, tiny state | Closer to "N per minute" as users understand it |
| Central vs local counters | Accurate; extra latency and dependency | Fast, independent; approximate |
| Reject vs queue | Immediate, clear signal | Smooths bursts; adds latency and memory |
| Fail open vs closed | Availability first | Protection first |
| Per user vs per tenant | Fair among users | Matches billing; noisy user affects colleagues |
| At the gateway vs in the service | One place, generic | Knows cost and business context |

## 9. Anti-patterns

- **Non-atomic check and update** across instances.
- **Per-instance limits that ignore autoscaling:** the effective limit changes with the pod count.
- **Trusting `X-Forwarded-For` from anyone.**
- **Limiting by IP only.**
- **Returning 200 or 500** instead of 429.
- **No `Retry-After`,** which encourages clients to retry immediately.
- **Relying on rate limits for DDoS protection:** by the time the request reaches your app, the bandwidth is already used.
- **Counters without expiry:** Redis memory grows forever.
- **Limiting health checks** and internal monitoring.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| At the gateway | Spring Cloud Gateway `RequestRateLimiter` (token bucket in Redis) |
| Inside a service, distributed | Bucket4j with Redis, Hazelcast or JDBC; Redisson `RRateLimiter` |
| Outbound calls, per instance | Resilience4j `RateLimiter` |
| At the proxy | NGINX `limit_req`, Envoy local and global rate limits |

```yaml
# Route filter in Spring Cloud Gateway: 10/s sustained, burst of 20
filters:
  - name: RequestRateLimiter
    args:
      key-resolver: "#{@clientKeyResolver}"
      redis-rate-limiter.replenishRate: 10
      redis-rate-limiter.burstCapacity: 20
      redis-rate-limiter.requestedTokens: 1
```

```java
@Bean
KeyResolver clientKeyResolver() {
    // Authenticated identity, never a header the client can set.
    // Requests without a principal have no key and are denied by default.
    return exchange -> exchange.getPrincipal().map(Principal::getName);
}
```

The core of a token bucket is only a few lines. This version works for one JVM; the distributed form runs the same steps inside a Redis script:

```java
synchronized boolean tryAcquire() {
    long now = System.nanoTime();
    tokens = Math.min(capacity, tokens + (now - last) / 1e9 * refillPerSecond);
    last = now;
    if (tokens < 1) return false;
    tokens -= 1;
    return true;
}
```

Resilience4j's `RateLimiter` counts **per JVM**. With 5 pods and a partner limit of 100/s, configure 20/s per pod or use a distributed limiter.

## 11. Design Checklist

- [ ] The purpose is clear: fairness, cost, security or billing
- [ ] Algorithm chosen on burst behaviour
- [ ] Key cannot be forged, and shared IPs are considered
- [ ] Check and update are atomic across instances
- [ ] Counters expire
- [ ] Behaviour is defined for when the counter store is unavailable
- [ ] 429 with `Retry-After` and a clear message; limits documented for clients
- [ ] Limits come from measurements and were tried in shadow mode
- [ ] Load shedding exists for overload within the limits
- [ ] Rejections are monitored per client and route
- [ ] Outbound calls respect partners' limits

---

## 12. Interview Questions

1. **Token bucket vs leaky bucket?**
   A token bucket allows bursts up to its capacity while limiting the average. A leaky bucket outputs at a constant rate and queues or drops the excess.

2. **What is wrong with a fixed window?**
   A client can use the full limit at the end of one window and again at the start of the next, giving twice the limit in a short time.

3. **How do you rate-limit across many servers?**
   Shared counters in Redis updated atomically with a Lua script, or local counters with periodic synchronisation when a small overshoot is acceptable.

4. **What if Redis goes down?**
   Decide per endpoint. Usually fail open with a local limit as a backstop; fail closed for login or costly operations. Use a very short timeout on the Redis call.

5. **429 or 503?**
   429 when this client exceeded its limit; 503 when the server as a whole cannot take more work.

6. **Rate limiting vs load shedding?**
   Rate limiting is a per-client rule that applies even when the server is idle. Load shedding depends on the server's current health and applies to any client.

7. **How would you limit login attempts?**
   Combine limits per account and per IP, use growing delays or a CAPTCHA rather than a hard lockout, and fail closed.

8. **How do you handle requests with very different costs?**
   Charge a different number of tokens per operation, based on measured cost.

A full design exercise is in the [Rate Limiter case study](../../15-case-studies/rate-limiter).

---

## 13. References

- Alex Xu, *System Design Interview*, Vol. 1, chapter *Design a Rate Limiter*
- Stripe Engineering, *Scaling your API with rate limiters* (2017)
- Cloudflare, *How we built rate limiting capable of scaling to millions of domains* (2017)
- RFC 6585 (status 429), RFC 9110 (`Retry-After`), RFC 9457 (problem details)
- IETF draft, *RateLimit header fields for HTTP* (draft-ietf-httpapi-ratelimit-headers)
- Spring Cloud Gateway reference, *RequestRateLimiter GatewayFilter Factory*
- Google, *Site Reliability Engineering*, chapter 21, *Handling Overload*
