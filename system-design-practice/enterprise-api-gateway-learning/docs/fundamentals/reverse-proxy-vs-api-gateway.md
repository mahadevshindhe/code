# Reverse Proxy vs API Gateway

## 1. What is the concept?

A reverse proxy forwards traffic on behalf of servers: TLS termination, host/path routing, buffering, caching. An API gateway is a reverse proxy that also understands **API consumers**: who is calling, under which contract, and with what quota.

## 2. Why is it required?

The distinction drives cost. Teams buy or build a gateway when they need a proxy, or stretch an Nginx config into an unmaintainable home-grown gateway. Naming the needed capability prevents both.

## 3. Business problem it solves

It avoids paying operational and licence cost for API management when the need is routing, and it avoids security gaps when consumer identity is handled by hand-written proxy rules.

## 4. Architecture and design

| Question | Reverse proxy | API gateway |
|---|---|---|
| Unit of configuration | Virtual host, location | API, route, consumer, plan |
| Identity | Usually TLS or basic auth | JWT, API key, OAuth2, per-consumer policy |
| Quota | Per IP | Per consumer, per product |
| Change rate | Infrequent, ops-owned | Frequent, shared with API teams |
| Typical products | Nginx, HAProxy, Traefik Proxy | Kong, APISIX, Spring Cloud Gateway |

The boundary is blurred: Kong and APISIX are built on Nginx/OpenResty, and Traefik Proxy has middleware. Classify by the capabilities you *use*, not by product name.

## 5. How it works internally

Both match a request and copy bytes between two connections. A gateway inserts a consumer-resolution step between routing and proxying. That step produces an identity which later policy (rate limit, ACL, transformation) keys on. Without it, per-consumer policy is impossible, which is why IP-based limits on a proxy fail behind NAT.

## 6. Real-world enterprise example

An insurer ran Nginx for its web portal. When brokers needed API access with different quotas, the team added maps of API keys to Nginx config. At 25 brokers, every onboarding needed a reload and an ops ticket. They kept Nginx for the portal and put a gateway only in front of `/broker-api`.

## 7. Architecture diagram

```mermaid
flowchart TB
  subgraph RP["Reverse proxy path"]
    A1["Request"] --> A2["Match host and path"] --> A3["Forward"]
  end
  subgraph GW["API gateway path"]
    B1["Request"] --> B2["Match route"] --> B3["Resolve consumer"] --> B4["Apply consumer policy"] --> B5["Forward"]
  end
```

## 8. Advantages and disadvantages

**Advantages**

- Proxy: fewer moving parts and very predictable performance
- Gateway: consumer-aware policy and onboarding without redeployment

**Disadvantages**

- Proxy: consumer features end up as fragile custom config
- Gateway: more state, more upgrades, more ways to misconfigure

## 9. Design considerations

- List the consumers. If the answer is "our own frontend", start with a proxy.
- If you need both, chain them deliberately and terminate TLS once, or re-encrypt knowingly.
- Set trusted-proxy configuration at every hop, or client IPs can be spoofed via `X-Forwarded-For`.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Choosing by brand instead of capability | Write the required capabilities first, then map products to them |
| Two layers both rewriting paths | Debugging becomes guesswork; give path rewriting to one layer |
| Rate limiting by IP for APIs | Corporate NAT users share one limit; key on consumer identity |

## 11. When to use and when not to use

**Good fit**

- Use a proxy for static content, a single app, or TLS offload
- Use a gateway for external consumers with separate contracts

**Poor fit or caution**

- Do not deploy a gateway just to get path routing
- Do not extend a proxy with custom scripts to imitate consumer management

## 12. Related practical labs

- [Lab 01 – Spring Cloud Gateway](../../labs/01-spring-cloud-gateway/README.md)
- [Lab 07 – Traefik Proxy](../../labs/07-traefik-api-gateway/README.md)

## 13. Interview questions

1. **Is Traefik an API gateway?**<br/>Traefik Proxy OSS is a strong proxy and ingress with useful middleware. Its feature matrix places JWT, OIDC and API-key authentication in the commercial Traefik Hub.
2. **When would you run both?**<br/>When a CDN/WAF/proxy tier handles generic edge traffic and a gateway serves only API paths.
3. **What breaks first when a proxy is stretched into a gateway?**<br/>Consumer lifecycle: issuing, rotating and revoking credentials, and per-consumer quotas.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
