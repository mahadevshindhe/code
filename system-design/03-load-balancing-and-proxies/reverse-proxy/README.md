# Reverse Proxy

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

A **reverse proxy** sits in front of servers and receives client requests on their behalf. Clients only ever talk to the proxy. It decides which backend handles each request, forwards it, and relays the response.

```
          forward proxy                                reverse proxy
clients ─► [proxy] ─► internet ─► servers      clients ─► internet ─► [proxy] ─► servers
(acts for the clients: corporate egress,       (acts for the servers: routing, TLS, caching,
 content filtering, hiding client IPs)          rate limiting, hiding the backend topology)
```

### What a reverse proxy does

| Function | Example |
|---|---|
| **Routing** | `/api/orders/**` → orders service, `/static/**` → object storage, `admin.shop.com` → admin app |
| **Load balancing** (L7) | Per-request balancing across a pool (see [Load Balancers](../load-balancers)) |
| **TLS termination** | Certificates in one place; HTTP/2 and HTTP/3 to clients, plain HTTP/1.1 or mTLS to backends |
| **Header management** | Add `X-Forwarded-For`/`Forwarded`, `X-Request-Id`; strip hop-by-hop and internal headers |
| **Caching** | Micro-cache API responses, serve static assets |
| **Compression** | gzip/Brotli at the edge |
| **Security** | Rate limiting, IP allow/deny lists, WAF rules, request size limits, hiding server software and versions |
| **Resilience** | Timeouts, retries, circuit breaking, serving stale content on errors |
| **Buffering** | Absorb slow clients so app threads aren't held by a phone on 3G (NGINX buffers by default) |
| **Observability** | Access logs, request ids, latency metrics, tracing headers for every request |

### Reverse proxy, load balancer, API gateway, service mesh

These overlap. The labels describe emphasis more than different technology:

| | Focus | Examples |
|---|---|---|
| Reverse proxy | Generic HTTP front door | NGINX, HAProxy, Envoy, Caddy, Traefik |
| L7 load balancer | Distributing requests over pools | AWS ALB, GCP HTTP(S) LB, Envoy |
| **API gateway** | Reverse proxy + API concerns: authentication (JWT/OAuth), API keys, quotas, request transformation, developer portal, monetization | Spring Cloud Gateway, Kong, Apigee, AWS API Gateway, Azure APIM |
| Ingress / Gateway API | Reverse proxy configured by Kubernetes resources | ingress-nginx, Envoy Gateway, Istio gateway |
| Service mesh sidecar | A reverse and forward proxy next to *every* service, for east-west traffic: mTLS, retries, balancing, telemetry | Istio (Envoy), Linkerd |

## 2. Why It Matters for an Architect

- **It is the front door.** Every external request passes through it, so it is where you enforce cross-cutting policy once instead of in 50 services: TLS, auth, rate limits, request ids, logging.
- **It decouples clients from topology.** Services can be split, moved, renamed or replaced behind stable public URLs. The strangler fig migration pattern is mostly proxy routing.
- **It is a critical path and a scaling bottleneck.** Its timeouts, retries, buffering and caching shape the latency and failure behavior of the whole system.
- **It changes what backends see:** the client IP, scheme and host arrive in headers. Backends must trust those headers only from the proxy.

## 3. Scenario: Routing and Per-Request Balancing

[`ReverseProxy`](src/main/java/com/sysdesign/proxy/ReverseProxy.java) is a real L7 proxy on the JDK HttpServer and HttpClient. It sits in front of real [`Upstream`](src/main/java/com/sysdesign/proxy/upstream/Upstream.java) servers that report what they received:

```
GET /api/orders/42 -> service=orders-1 path=/42 method=GET x-forwarded-for=127.0.0.1 ...
GET /api/users/7   -> service=users-1 path=/7 method=GET ...
GET /admin         -> 404 404 no route for /admin
10 requests on ONE kept-alive client connection -> orders-1: 5, orders-2: 5 (L7 balances requests)
```

- **Longest prefix wins** (`/svc/special` beats `/svc`), and the route can strip its prefix so services don't need to know their public path.
- Unknown paths are rejected at the proxy and never reach a service.
- Because it parses HTTP, the proxy balances **every request**, even on one kept-alive client connection. Compare the L4 balancer in [Load Balancers](../load-balancers), where all 30 requests landed on one backend.

## 4. Scenario: Headers Added, Removed and Hidden

```
upstream saw: service=users-1 path=/7 method=GET
              x-forwarded-for=203.0.113.9, 127.0.0.1
              x-forwarded-host=127.0.0.1:52674
              x-request-id=e9ac4111-0605-4ecf-9602-610fdd4d7c19
              keep-alive-header=null
client got Server header: (none: upstream's 'Jetty(9.4.1) on host ip-10-0-3-17' hidden), X-Request-Id: e9ac4111-...
```

| Header | Rule |
|---|---|
| `X-Forwarded-For` | **Append** the client IP; the chain reads `client, proxy1, proxy2` |
| `X-Forwarded-Proto` / `-Host` | Original scheme and host, so the app builds correct redirect and absolute URLs |
| `Forwarded` (RFC 7239) | Standardized version of the above: `Forwarded: for=203.0.113.9;proto=https;host=shop.com` |
| `X-Request-Id` / `traceparent` | Generate if missing; return it to the client and log it everywhere for correlation |
| Hop-by-hop (`Connection`, `Keep-Alive`, `TE`, `Upgrade`, `Transfer-Encoding`, ...) | **Remove**: they describe one connection, not the end-to-end request |
| `Server`, `X-Powered-By`, internal debug headers | **Remove** from responses: they give attackers version information |

**Security: trusting forwarded headers.** Anyone can send `X-Forwarded-For: 1.2.3.4`. Backends must take the client IP from the **rightmost** entry added by a proxy they trust, and only when the request came from that proxy. Otherwise IP-based rate limits and audit logs can be spoofed. In Spring Boot: `server.forward-headers-strategy=native` (or `framework`) plus a restricted list of trusted proxies.

## 5. Scenario: Micro-caching and Request Coalescing

[`ResponseCache`](src/main/java/com/sysdesign/proxy/cache/ResponseCache.java), with the upstream returning `Cache-Control: public, max-age=5`:

```
50 concurrent requests on a cold cache -> upstream hits: 1, MISS responses: 1
100 more requests within 5 s         -> upstream hits: 1
```

- **Micro-caching:** caching even for 1–5 s turns 10,000 req/s on a hot endpoint into a handful of upstream requests, with at most a few seconds of staleness.
- **Request coalescing** (NGINX `proxy_cache_lock`, Varnish request collapsing, CDN "origin shield"): when a hot key expires, only one request goes upstream and the rest wait for it. Without it, every expiry is a **cache stampede** on the backend.
- Respect `Cache-Control`. Never cache `private` or `no-store` responses, or anything with `Set-Cookie` or `Authorization`, in a shared cache.
- `stale-while-revalidate` and `stale-if-error` let the proxy keep serving during a refresh or an outage.

## 6. Scenario: Rate Limiting

[`TokenBucket`](src/main/java/com/sysdesign/proxy/ratelimit/TokenBucket.java), per API key (burst 5, refill 1/s):

```
8 rapid requests -> 200 200 200 200 200 429 429 429  (Retry-After: 1 s)
another key is unaffected -> 200
```

| Algorithm | Behavior |
|---|---|
| **Token bucket** | Allows bursts up to capacity, then a sustained rate. The common default (NGINX `burst`, Envoy, Bucket4j) |
| Leaky bucket | Smooths output to a constant rate (queue) |
| Fixed window | N per minute; bursts at window edges (2N across a boundary) |
| Sliding window log / counter | Accurate, more memory or approximation |

Design notes:
- Key by API key, user or tenant, not just IP (NATs share IPs; attackers rotate them).
- Return **429 + `Retry-After`** so well-behaved clients back off.
- Per-node buckets allow N × limit across N proxy nodes. For a global limit, use Redis (atomic Lua script or `INCR` + TTL) or a rate-limit service (Envoy RLS), and accept a little extra latency.
- Rate limiting protects capacity. Load shedding (rejecting when the backend is saturated) protects it from the other side. You want both.

## 7. Scenario: Upstream Failures

```
orders-1 crashed; 6 GETs -> 6 succeeded (connection refused, retried on orders-2)
2 POSTs (not retried, not idempotent) -> 502, 200  [502 upstream http://127.0.0.1:52666 unreachable]
users-1 takes 2 s, proxy timeout 500 ms -> 504 504 upstream http://127.0.0.1:52669 did not answer within 500 ms
```

| Status | Meaning at a proxy |
|---|---|
| **502 Bad Gateway** | Upstream unreachable, refused, reset, or sent garbage |
| **503 Service Unavailable** | No healthy upstream, or load shedding / circuit open |
| **504 Gateway Timeout** | Upstream didn't answer within the proxy's timeout |

Retry rules the proxy follows:
- **Connection failures** (the request never reached the app) are safe to retry for idempotent methods on another upstream.
- **Timeouts are not retried:** the upstream may still be processing it, and retrying a slow service doubles its load at the worst moment.
- **POST is never retried** automatically. Use idempotency keys (see [REST API Design](../../02-networking-and-apis/rest-api-design)).
- The demo keeps routing half the requests to the dead `orders-1` and pays a retry each time. Real proxies add **passive health checks / outlier ejection** to stop trying it (see [Load Balancers](../load-balancers)).

**Timeout budget:** the proxy timeout must be longer than the upstream's own work (or you get 504s for requests that succeed) and shorter than the client's timeout (or the client gives up first and the proxy keeps working for nobody). Align them: client > gateway > service > database.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Edge tier | One shared gateway: one place for policy | Gateway per domain/team (BFF): autonomy, no shared bottleneck |
| Logic in the proxy | Thin (routing, TLS, limits): simple, fast | Rich (auth, transformation, aggregation): fewer service duties, but the gateway becomes a monolith |
| Caching at the proxy | Fast, protects backends | Staleness, invalidation, risk of caching personal data |
| Buffering | On: protects app threads from slow clients | Off: needed for streaming (SSE, large downloads, gRPC streams) |
| Rate limit scope | Local per node: no extra hop | Global (Redis): accurate, extra latency and a dependency |
| Product | NGINX/HAProxy: battle-tested, static config | Envoy: dynamic config (xDS), rich telemetry; Spring Cloud Gateway: Java filters, Spring ecosystem |

## 9. Anti-patterns

- **Business logic in the gateway** (pricing rules, orchestration). It becomes a distributed monolith that every team must change.
- **Trusting `X-Forwarded-For` from anyone.**
- **Retries at the proxy and in the client and in the service**, which multiplies load during an incident.
- **Default timeouts** (often 60 s), so threads pile up waiting on a dead service.
- **Caching authenticated responses** in a shared cache.
- **Single proxy instance,** or proxies sized without load testing. They are the first thing to fall over.
- **Leaking internals:** `Server: Apache/2.4.29 (Ubuntu)`, stack traces in error pages, internal host names.
- **Response buffering on SSE or streaming endpoints**, which stops events from being delivered (`X-Accel-Buffering: no`).

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Java API gateway | **Spring Cloud Gateway** (routes with predicates such as `Path=/api/orders/**` and filters such as `StripPrefix=2`, `RequestRateLimiter` with Redis, `CircuitBreaker`, `Retry`); available in reactive and MVC/virtual-thread variants |
| Forwarded headers in the app | `server.forward-headers-strategy=native|framework`, `server.tomcat.remoteip.internal-proxies` |
| Request ids / tracing | Micrometer Tracing (W3C `traceparent`), log correlation with MDC |
| Rate limiting in Java | Bucket4j (with Redis/Hazelcast for distributed), Resilience4j `RateLimiter` |
| Caching | NGINX `proxy_cache` + `proxy_cache_lock`, Varnish, CDN; Spring `ShallowEtagHeaderFilter` for ETags |
| Non-Java proxies | NGINX, HAProxy, Envoy, Traefik, Caddy |
| Kubernetes | Ingress (ingress-nginx), Gateway API (`HTTPRoute`), Istio `VirtualService` |

## 11. Design Checklist

- [ ] Routes documented; unknown paths rejected at the edge
- [ ] TLS terminated at the proxy, with a decision on re-encryption to backends
- [ ] `X-Forwarded-*` / `Forwarded` set correctly; backends trust them only from known proxies
- [ ] Request id generated, propagated and returned; access logs include it
- [ ] Hop-by-hop and internal headers stripped; server software hidden
- [ ] Timeouts aligned (client > gateway > service); retries only for safe cases, at one layer
- [ ] Rate limits per key/tenant with 429 + Retry-After; global limits where needed
- [ ] Caching rules respect `Cache-Control`; request coalescing on hot keys
- [ ] Buffering disabled for streaming routes; request size limits set
- [ ] The proxy tier is redundant, autoscaled and load-tested

## 12. Code Examples

| Package | Scenario |
|---|---|
| [`proxy`](src/main/java/com/sysdesign/proxy/ReverseProxy.java) | Longest-prefix routing, prefix stripping, per-request round robin, forwarded headers, hop-by-hop removal, retry on connection failure, 502/504/429 |
| [`cache`](src/main/java/com/sysdesign/proxy/cache) | `Cache-Control`-aware micro-cache with request coalescing |
| [`ratelimit`](src/main/java/com/sysdesign/proxy/ratelimit) | Token bucket with an injectable clock |
| [`upstream`](src/main/java/com/sysdesign/proxy/upstream) | Backend server that echoes what it received; can be slowed down or crashed |

### Run it

From `03-load-balancing-and-proxies/`:

```bash
mvn test -pl reverse-proxy
java -cp reverse-proxy/target/classes com.sysdesign.proxy.ProxyDemo
```

---

## 13. Interview Questions

1. **Forward proxy vs reverse proxy?**
   A forward proxy acts for clients (egress control, anonymity, filtering). A reverse proxy acts for servers (routing, TLS, caching, load balancing, hiding topology).

2. **Reverse proxy vs load balancer vs API gateway?**
   An L7 LB is a reverse proxy focused on distribution. An API gateway is a reverse proxy plus API concerns (auth, keys, quotas, transformations, developer portal). The same software (Envoy, NGINX) can play all three roles.

3. **How does a backend learn the real client IP behind a proxy?**
   From `X-Forwarded-For` / `Forwarded` (or PROXY protocol at L4), taking the entry added by the closest trusted proxy and trusting the header only from known proxy addresses.

4. **What are hop-by-hop headers and why remove them?**
   Headers about a single connection (`Connection`, `Keep-Alive`, `TE`, `Upgrade`, `Transfer-Encoding`). Forwarding them would apply one connection's settings to another and enables request smuggling tricks.

5. **How would you rate limit across 20 gateway nodes?**
   A shared store (Redis with an atomic token-bucket script, or a central rate-limit service), keyed by API key or tenant, returning 429 + Retry-After. Or local limits of limit/N per node if approximate is acceptable.

6. **What is a cache stampede and how does a proxy prevent it?**
   Many concurrent misses on an expired hot key all hit the backend. Prevent it with request coalescing (one fetch, others wait), stale-while-revalidate, and jittered TTLs.

7. **When should a proxy retry?**
   Only when it's safe: connection failures, or idempotent requests on another upstream, with a retry budget. Not on timeouts for non-idempotent work, and not at several layers at once.

8. **What goes into an API gateway, and what shouldn't?**
   In: routing, TLS, authentication, rate limits, request ids, simple header transforms, observability. Out: business rules, orchestration across services, data aggregation logic (use a BFF service instead).

9. **How do you avoid the gateway being a single point of failure and bottleneck?**
   Run it stateless and horizontally scaled across zones behind an L4 LB or anycast, keep it thin, load test it, and consider separate gateways per domain or client type.

10. **502 vs 503 vs 504?**
    502: the upstream is broken or unreachable. 503: no capacity or healthy upstream (or shedding). 504: the upstream was too slow for the proxy's timeout.

---

## 14. References

- NGINX docs, *Reverse proxy*, *proxy_cache* (`proxy_cache_lock`, `proxy_cache_use_stale`), *limit_req*
- Envoy docs, *HTTP connection management*, *Rate limiting*, *Outlier detection*
- RFC 7239 (Forwarded header), RFC 9110 section 7.6.1 (Connection, hop-by-hop fields)
- Spring Cloud Gateway reference
- Chris Richardson, *Microservices Patterns*, ch. 8 (API gateway, BFF)
- Cloudflare blog, *How we built rate limiting capable of scaling to millions of domains*
