# CDN

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

A **Content Delivery Network** is a globally distributed set of caching reverse proxies (**PoPs**, points of presence) that serve content from close to the user.

```
user (Sydney) ─► DNS/anycast ─► edge PoP SYD ──miss──► origin shield (regional tier) ──miss──► origin (us-east-1)
                                 │ hit: ~10 ms                                                    ~200 ms away
```

What a CDN does:
- **Caches** static assets (JS, CSS, images, video segments) and, with care, API responses and HTML.
- **Cuts latency:** TCP+TLS handshakes end at a nearby PoP; the CDN keeps warm, optimized connections to the origin.
- **Offloads the origin:** most requests never reach your servers.
- **Absorbs attacks and spikes:** DDoS protection, WAF, rate limiting and bot management at the edge.
- **Runs code at the edge:** Cloudflare Workers, CloudFront Functions / Lambda@Edge, Fastly Compute (redirects, A/B tests, auth checks, personalization).
- Optimizes images and video on the fly (resizing, WebP/AVIF, HLS/DASH packaging).

Routing users to a PoP: **anycast** (the same IP announced from every PoP; BGP picks the nearest), or **DNS-based** (the authoritative DNS answers with a nearby PoP's IP, see [DNS](../../02-networking-and-apis/dns)).

**Push vs pull CDN:** a pull CDN fetches from the origin on a miss (the default). A push CDN gets content uploaded ahead of time (large files, game patches, video libraries).

## 2. Why It Matters for an Architect

- **Latency is physics.** A round trip Sydney ↔ Virginia is ~200 ms, and a page load needs several. Only moving content closer fixes that.
- **Offload is capacity.** At 95% offload, the origin serves 1 request in 20, so you size for that, not for peak user traffic.
- The **HTTP caching headers you send are your CDN configuration.** Wrong headers either serve personal data to strangers or make the CDN useless.
- **Invalidation is part of the release process** (versioned assets, purge APIs, surrogate keys).
- The CDN is in the request path for everything, so its outage is your outage. Large CDN outages have taken down much of the internet (Fastly 2021, Cloudflare 2019/2022/2025). Consider a multi-CDN setup for critical properties.

## 3. Scenario: Origin Offload and Tiered Caching

[`CdnDemo`](src/main/java/com/sysdesign/cdn/CdnDemo.java) with [`EdgeCache`](src/main/java/com/sysdesign/cdn/EdgeCache.java): 200,000 requests per hour across 20 PoPs, Zipf popularity over 5,000 pages, `s-maxage=300`:

```
PoPs -> origin directly    edge hit ratio  55.4%   origin requests 89,201   offload  55.4%
PoPs -> origin shield      edge hit ratio  55.4%   origin requests 29,240   offload  85.4%
```

Each PoP has its own cache. Without a shield, a page that expires is refetched from the origin **by each of the 20 PoPs**. An **origin shield** (a mid-tier cache that all PoPs use as their upstream: CloudFront Origin Shield, Cloudflare Tiered Cache, Fastly shielding) collapses them into one origin fetch. Here it cuts origin traffic 3×. More PoPs means a smaller share of traffic per PoP and lower edge hit ratios, which makes the shield more valuable.

## 4. Scenario: The Cache Key

[`CacheKey`](src/main/java/com/sysdesign/cdn/CacheKey.java), 1,000 visits to one article via shared links:

```
key = URL as sent          -> hit ratio  10.1%
key = normalized URL       -> hit ratio  99.9%  (sorted params, utm_*/fbclid dropped, host lowercased)
```

By default the full URL is the cache key, so `?utm_source=twitter` and `?utm_source=newsletter` are separate objects. Configure the key: include only the query parameters that change the response (an allow-list is safer than a deny-list), and normalize ordering and case. Headers in `Vary` (e.g. `Accept-Encoding`, `Accept-Language`) multiply variants. **Never `Vary: User-Agent` or `Cookie`** on cacheable content.

The opposite mistake is worse: leaving out something that *does* change the response (the user, the currency, the language) serves one user's version to another. That is the root of many **cache poisoning** and **web cache deception** attacks.

## 5. Scenario: Cache-Control, Stale-While-Revalidate and Stale-If-Error

[`CacheControl`](src/main/java/com/sysdesign/cdn/CacheControl.java). The origin sends `max-age=10, s-maxage=60, stale-while-revalidate=30, stale-if-error=600` and dies at t=200 s:

```
t=  0s MISS                                     200 home v1
t= 30s HIT                                      200 home v1
t= 70s STALE (revalidating)                     200 home v1
t= 75s HIT                                      200 home v1
t=200s STALE (origin error 503)                 200 home v1
t=700s STALE (origin error 503)                 200 home v1
t=900s ERROR                                    502 pop: upstream failed with 503
/account (private) -> BYPASS
/account (private) -> BYPASS
origin requests: 7, background revalidations: 1
```

- `s-maxage=60` applies to shared caches (CDN); browsers use `max-age=10`. Keep browser TTLs short when you can purge the CDN but can't purge browsers.
- **stale-while-revalidate** (t=70): the user gets the cached copy instantly and the edge refreshes it in the background. No user waits for the origin.
- **stale-if-error** (t=200 to t=700): with the origin down, the edge keeps serving the last good copy for up to 600 s past expiry (counted from the t=70 refresh). At t=900 that window has passed and users get an error. This is a cheap way to survive origin outages for read-mostly content.
- `private` (and `no-store`) responses are never stored by a shared cache.

| Header | Meaning |
|---|---|
| `Cache-Control: public, max-age=N` | Anyone may cache for N seconds |
| `s-maxage=N` | Overrides max-age for shared caches (CDN) only |
| `private` | Only the browser may cache (per-user content) |
| `no-store` | Nobody caches (secrets, banking) |
| `no-cache` | Cache, but revalidate with the origin before every use (ETag/Last-Modified → 304) |
| `immutable` | Will never change at this URL: don't even revalidate |
| `stale-while-revalidate`, `stale-if-error` | Serve stale during refresh or failure (RFC 5861) |
| `ETag` / `Last-Modified` | Conditional requests (`If-None-Match`) → `304 Not Modified` saves bandwidth |
| `Surrogate-Control`, `CDN-Cache-Control` | CDN-only directives, stripped before the browser |

## 6. Scenario: Invalidation

```
price of product 42 changes; it appears on 3 pages, cached in 3 PoPs
purge URL /p/42           -> 3 objects removed; /c/shoes and / still show the old price
purge tag product-42      -> 6 more objects removed across all PoPs; product 7 untouched: true
new deploy                -> HTML now references /static/app.8b2e07.js: a new URL, nothing to purge, old bundle ages out
```

| Approach | How | Use for |
|---|---|---|
| **Versioned (fingerprinted) URLs** | `app.3f9a1c.js` with `max-age=31536000, immutable`; the HTML points to new names on deploy | All static assets: the best option, no purge ever |
| **Purge by URL** | API call per URL | Single pages; misses every page that embeds the data |
| **Surrogate keys / cache tags** | Origin tags responses (`Surrogate-Key: product-42 category-shoes`); purge by tag | Data that appears on many pages (Fastly, Cloudflare Enterprise, Akamai) |
| **Short TTL + SWR** | Accept seconds of staleness | Fast-changing content, APIs |
| Purge everything | Last resort | Causes a miss storm on the origin |

Purges take time to propagate (seconds on modern CDNs, minutes on some) and are rate-limited.

## 7. Scenario: Signed URLs

[`UrlSigner`](src/main/java/com/sysdesign/cdn/UrlSigner.java):

```
valid link -> 200   path changed to ep2 -> 403   same link 6 min later (5 min expiry) -> 403
```

For paid or private content, the application signs `path + expiry` with a secret shared with the CDN. The edge verifies the HMAC itself, without calling the origin, and the signature parameters are excluded from the cache key, so every subscriber's unique link hits the same cached object. Use short expiries, and signed cookies for many files (an HLS playlist plus its segments).

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| What to cache | Static assets only: safe, simple | HTML/API at the edge: big latency and offload wins; requires careful keys and headers |
| TTL | Long + versioned URLs / purge: high hit ratio | Short + SWR: fresher, more origin traffic |
| Tiering | Edge → origin: simple | Edge → shield → origin: better offload, one more hop on a miss |
| Personalization | At the origin (bypass the cache) | At the edge (Workers, ESI, cached fragments + edge assembly) |
| Providers | Single CDN: simpler, cheaper | Multi-CDN: resilience and price leverage; config parity is hard |
| Routing | Anycast: fast failover, DDoS absorption | DNS-based: finer control, subject to resolver caching |

## 9. Anti-patterns

- **Caching responses that depend on cookies or auth** without the key including them (data leaks).
- **`Vary: User-Agent` / `Vary: Cookie`**, which effectively turns off caching.
- **Same file name across deploys** with long TTLs, so users get a mix of old and new JS.
- **Purge-everything on every deploy.**
- **No `stale-if-error`** on content that could survive an origin outage.
- **Leaving the origin open to the internet** when the CDN is the intended front door. Restrict it to CDN IP ranges or authenticated origin pulls, or attackers bypass the WAF.
- **Ignoring query-string noise** (tracking parameters) in cache keys.
- **Sending `Set-Cookie` on static assets,** which makes many CDNs refuse to cache them.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Cache headers from Spring MVC | `ResponseEntity.ok().cacheControl(CacheControl.maxAge(60, SECONDS).sMaxAge(...).staleWhileRevalidate(...))`, `CacheControl.noStore()` |
| ETags | `ShallowEtagHeaderFilter`, or `WebRequest.checkNotModified(etag)` for cheap 304s |
| Static asset fingerprinting | Spring `VersionResourceResolver` (content hash), or frontend bundlers (Vite, webpack) |
| Static resource caching | `spring.web.resources.cache.cachecontrol.max-age`, `...cache.cachecontrol.cache-public` |
| Surrogate keys | Add `Surrogate-Key` / `Cache-Tag` headers in an interceptor; purge via the CDN API from domain events |
| Signed URLs | AWS SDK `CloudFrontUtilities.getSignedUrlWithCannedPolicy`; S3 presigned URLs for direct upload/download |
| Forwarded headers behind a CDN | `server.forward-headers-strategy` (see [Reverse Proxy](../../03-load-balancing-and-proxies/reverse-proxy)) |

## 11. Design Checklist

- [ ] Every response has an explicit `Cache-Control` (public/private/no-store + TTLs)
- [ ] Static assets fingerprinted with year-long `immutable` caching
- [ ] Cache key: only the parameters and headers that change the response; no per-user data in shared entries
- [ ] Origin shield / tiered cache enabled; offload ratio monitored
- [ ] `stale-while-revalidate` and `stale-if-error` on suitable content
- [ ] Invalidation strategy (versioning, surrogate keys) automated in the deploy or data-change path
- [ ] Origin locked down to the CDN; WAF and rate limiting configured
- [ ] Private content via signed URLs or cookies with short expiries
- [ ] CDN metrics (hit ratio, origin errors, 4xx/5xx by PoP) in dashboards; plan for a CDN outage

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`EdgeCache`](src/main/java/com/sysdesign/cdn/EdgeCache.java) | Edge PoP / origin shield: TTL, SWR, stale-if-error, purge by URL and tag, signed-URL check |
| [`CacheControl`](src/main/java/com/sysdesign/cdn/CacheControl.java) | Shared-cache view of `Cache-Control` |
| [`CacheKey`](src/main/java/com/sysdesign/cdn/CacheKey.java) | Raw vs normalized cache keys |
| [`UrlSigner`](src/main/java/com/sysdesign/cdn/UrlSigner.java) | HMAC-SHA256 signed URLs with expiry, constant-time comparison |
| [`Origin`](src/main/java/com/sysdesign/cdn/Origin.java) | The origin with surrogate keys, request counting and outages |
| [`CdnDemo`](src/main/java/com/sysdesign/cdn/CdnDemo.java) | All scenarios |

### Run it

From `04-caching/`:

```bash
mvn test -pl cdn
java -cp cdn/target/classes com.sysdesign.cdn.CdnDemo
```

---

## 13. Interview Questions

1. **How does a CDN reduce latency?**
   It serves cached content from a nearby PoP and terminates TCP/TLS close to the user, keeping persistent, tuned connections to the origin for misses.

2. **How are users routed to the nearest PoP?**
   Anycast (BGP chooses the nearest announcement) or geo/latency-aware DNS answers.

3. **What is an origin shield?**
   A mid-tier cache in front of the origin that all edge PoPs fetch from, so the origin sees one request per object per TTL instead of one per PoP.

4. **How do you deploy new JS/CSS without stale-asset problems?**
   Content-hashed file names with `immutable` year-long caching, and short-TTL HTML that references the new names.

5. **max-age vs s-maxage?**
   `max-age` applies to every cache; `s-maxage` overrides it for shared caches such as CDNs and proxies.

6. **What do stale-while-revalidate and stale-if-error do?**
   SWR serves stale content while refreshing in the background (hides origin latency). SIE serves stale content when the origin fails (hides outages).

7. **How do you invalidate a product that appears on many pages?**
   Surrogate keys / cache tags on each response and a purge by tag, or short TTLs with SWR.

8. **Can you cache API responses or personalized pages on a CDN?**
   Public, non-personal API responses, yes, with correct keys and TTLs. Personalized content: cache shared fragments and personalize at the edge (Workers/ESI), or bypass the cache.

9. **How do you protect paid video served via a CDN?**
   Signed URLs or cookies (HMAC + expiry verified at the edge), short expiries, token binding, and DRM for strong protection.

10. **What is web cache poisoning / cache deception?**
    Poisoning: an unkeyed input (a header) changes the response, and that response gets cached for everyone. Deception: tricking the CDN into caching a private page under a static-looking URL. Defenses: strict cache keys, `private`/`no-store` on personal responses, and normalizing URLs.

---

## 14. References

- RFC 9111 (HTTP Caching), RFC 5861 (stale-while-revalidate, stale-if-error), RFC 9213 (CDN-Cache-Control)
- Cloudflare docs: *Cache keys*, *Tiered Cache*, *Purge by tag*; Cloudflare blog posts on its outages
- AWS CloudFront docs: *Origin Shield*, *Signed URLs and cookies*, *Cache policies*
- Fastly docs: *Surrogate keys*, *Shielding*, *Serving stale content*
- Ilya Grigorik, *High Performance Browser Networking* (O'Reilly, free online)
- James Kettle (PortSwigger), *Practical Web Cache Poisoning* (2018)
