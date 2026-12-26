# URL Shortener

> Status: DONE. Notes, runnable full-stack application (backend + web page) and tests below.

Turn `https://example.com/a/very/long/path?with=parameters` into `http://localhost:8080/IKRn15i`, redirect visitors, and count clicks.

## Run it

Requires JDK 21+, Maven 3.9+ and a running Docker. From this folder:

```bash
docker compose up -d --wait     # PostgreSQL + Redis
mvn spring-boot:run             # then open http://localhost:8080
mvn test                        # starts its own throwaway containers
docker compose down             # stop; add -v to also delete the saved links
```

**Experiments**

| Try | What you see |
|---|---|
| `docker compose stop redis`, then open a short link | It still redirects, from PostgreSQL. Those clicks are not counted |
| `docker compose exec redis redis-cli keys 'url:*'` | The links that are cached |
| `docker compose exec redis redis-cli hgetall clicks` right after a click | Clicks not yet saved to PostgreSQL (saved every 5 s) |
| Run a second instance: `java -jar target/url-shortener-1.0.0.jar --server.port=8090` (after `mvn package`) | Both serve the same links, because the instances hold no state |

## 1. Requirements

**Functional:** shorten a URL; optional custom alias; optional expiry; redirect; click count per link.

**Non-functional**
- Redirects matter most: low latency and high availability. A broken redirect breaks other people's pages.
- Far more reads than writes (assume 100:1).
- A code never points to a different URL later.
- Generated codes should not be guessable from earlier ones.
- Click counts may lag by seconds and may lose a few clicks in a crash.

**Out of scope:** accounts, editing or deleting links, detailed analytics, and [rate limiting](../rate-limiter), which has its own case study.

## 2. Estimation

Assumptions: 100 million new links a month, 100 redirects per link created, 500 bytes per row, kept for 5 years.

| Quantity | Calculation | Result |
|---|---|---|
| Writes | 100M / 2.6M seconds | ~40/s |
| Redirects | 40 × 100 | ~4,000/s average, ~20,000/s at a 5× peak |
| Links after 5 years | 100M × 60 | 6 billion |
| Storage | 6B × 500 B | ~3 TB before indexes and replicas |
| Code length | 62⁶ = 57B, 62⁷ = 3.5T | 7 characters: 6B links use about 0.2% of the codes |
| Cache | 20% of 333M daily redirects × 250 B | ~17 GB at most; less, because popular links repeat |

**What this tells us:** writes are easy for one database. The work is in serving reads, which a cache handles well. Storage is what eventually forces sharding.

## 3. API

| Request | Success | Errors |
|---|---|---|
| `POST /api/links` with `{"url", "alias"?, "expiresInDays"?}` | `201` + link | `400` invalid input, `409` alias taken |
| `GET /api/links/{code}` | `200` + link with `clicks` | `404` |
| `GET /{code}` | `302` + `Location` | `404` unknown, `410` expired |

```bash
curl -X POST localhost:8080/api/links -H 'Content-Type: application/json' \
     -d '{"url":"https://example.com/live","alias":"live-demo","expiresInDays":7}'
```
```json
{"code":"live-demo","shortUrl":"http://localhost:8080/live-demo","longUrl":"https://example.com/live",
 "createdAt":"2026-12-25T16:23:15.896746Z","expiresAt":"2027-01-01T16:23:15.896746Z","clicks":0}
```

- Aliases are 4-32 letters, digits, `-` or `_`. URLs must be `http` or `https`, up to 2,048 characters.
- Errors use problem details (RFC 9457), and the page shows their `detail` text.
- Shortening the same URL twice gives two links, so each has its own expiry and count.

## 4. Data Model

**PostgreSQL** is the source of truth ([`schema.sql`](src/main/resources/schema.sql)):

```
links(code PK, long_url, created_at, expires_at NULL, clicks)      link_id_seq
```

Every query is by `code`, so the primary key is the only index needed.

**Redis** holds two kinds of data:

| Key | Type | Expires | If lost |
|---|---|---|---|
| `url:{code}` | string: long URL | 24 h, or when the link expires if sooner | Reloaded from PostgreSQL |
| `clicks` | hash: code → clicks not yet saved | No | Those clicks are gone |

Redis runs with `volatile-lru`, which evicts only keys that have an expiry. When memory is full, cached URLs go and unsaved clicks stay. `allkeys-lru` could throw the clicks away.

## 5. High-Level Design

```
 browser ──► load balancer* ──► app instance 1..N ──► Redis       url:{code}, clicks
                                (stateless)      └──► PostgreSQL  links, link_id_seq

 * not included; run two instances on different ports to see that any of them can serve any link
```

**Create**
```
POST ─► validate ─► nextval() ─► shuffle + base62 ─► INSERT ... ON CONFLICT DO NOTHING ─► 201
                       ▲                                        │ code already used as an alias
                       └────────────────────────────────────────┘
```

**Redirect**
```
GET /{code} ─► Redis ── hit ───────────────────────────► count click ─► 302
                 └─ miss or Redis down ─► PostgreSQL ─► cache ─┘
                                             └─ unknown: 404, expired: 410
```

**Save clicks**
```
every 5 s: read and clear "clicks" in one atomic step ─► UPDATE links in one transaction
                                                              └─ failed: put the counts back in Redis
```

## 6. Deep Dive: Generating Codes

| Approach | Good | Bad |
|---|---|---|
| Hash the URL (first 7 characters) | Same URL gives the same code | Collisions need checks and retries |
| Random code | Simple, no coordination, not guessable | Collisions, checked on every insert; more likely as the table fills |
| Counter in base62 | Never collides, shortest codes | `...01`, `...02`: anyone can walk through all links and see your volume |
| Key generation service | Fast; codes are prepared in advance | Another service to run and keep available |
| **Counter, shuffled with a secret (used here)** | Never collides with itself, not guessable | The secret must be kept safe |

[`ShortCodes`](src/main/java/com/sysdesign/urlshortener/ShortCodes.java) shuffles with a small **Feistel network**: split the number in two halves and repeatedly mix one into the other using a keyed hash. Each step can be reversed, so two ids can never produce the same code. Three consecutive ids gave `IKRn15i`, `IRiWeuX` and `rgMOaGh`.

- The shuffle works on 42 bits, slightly more than 62⁷. If a result is too large it is shuffled again until it fits (**cycle walking**), which keeps the codes unique.
- A simple `id × prime mod 62⁷` also mixes ids up, but the difference between consecutive codes is constant, so two codes reveal the rest.
- A generated code can still match an existing **custom alias**. The insert then does nothing and the next id is used.
- Changing the secret is safe for existing links. New codes may occasionally hit an old one, and the same retry handles it.
- An unguessable code is not access control. Anyone with the link can open it.

## 7. Deep Dive: Redirects

**301 or 302?**

| | 301 permanent | 302 temporary (used here) |
|---|---|---|
| Repeat visits | Browser may skip our server | Always reach our server |
| Load | Lower | Higher |
| Click counts | Miss repeat visits | Complete |
| Expiry | Browsers may keep redirecting | Respected |

**Caching** is [cache-aside](../../04-caching/caching-strategies). Links never change, so there is nothing to invalidate. The one rule is that a cache entry must not outlive its link, so its lifetime is capped at the link's remaining time.

**When Redis fails**, the redirect falls back to PostgreSQL. Two settings keep that fast: 200 ms timeouts, and rejecting commands immediately while disconnected. By default the Lettuce client queues them, so each request would wait for the timeout. In a local check, redirects took about 12 ms with Redis stopped, about the same as with it running. If Redis hangs instead of stopping, each request can still wait up to 600 ms (three calls); a [circuit breaker](../../09-microservices-patterns/circuit-breaker-resilience4j) would fix that.

## 8. Deep Dive: Counting Clicks

Updating the row on every redirect would turn each read into a write, and all visitors of a popular link would queue for the same row lock. Instead, [`ClickCounter`](src/main/java/com/sysdesign/urlshortener/ClickCounter.java) adds to a Redis hash and saves the totals every 5 seconds: 10,000 clicks on one link become a single `UPDATE`.

- **Several instances flush safely:** a Lua script reads and clears the hash in one step, so each click is taken once.
- **If the database fails,** the transaction rolls back and the counts return to Redis.
- **What can be lost:** clicks while Redis is down, clicks in Redis when it crashes, and a batch if the application dies between taking and saving it.

That is fine for a click counter. If clicks were billed, use [Kafka](../../06-messaging-and-streaming/kafka) with idempotent consumers instead.

## 9. Trade-offs

| Decision | Gain | Cost | Reconsider when |
|---|---|---|---|
| Real PostgreSQL + Redis, not in-memory simulations | Real failures and real behaviour | Needs Docker | You only want to study one algorithm |
| PostgreSQL, not a key-value store | Unique aliases, transactions, simple to run | Sharding is manual | Data outgrows one server; DynamoDB or Cassandra suit this access pattern |
| Database sequence | No extra component | Creating links needs the primary database | Many regions or shards: give each its own id range |
| 302 | Complete counts, working expiry | Every visit reaches us | Load matters more than counts |
| Clicks batched in Redis | Cheap redirects | Counts lag and can lose some | Clicks are worth money |
| Web page served by the backend | One thing to deploy, no CORS | Released together | A separate frontend team or a larger UI |

## 10. Bottlenecks and How to Scale

In the order you would probably meet them:

1. **Application CPU:** add instances behind a [load balancer](../../03-load-balancing-and-proxies/load-balancers).
2. **Database reads on cache misses:** add [read replicas](../../05-databases/replication). A brand-new link may not have reached the replica yet, so check the primary before returning 404.
3. **One very popular link** overloads a single Redis node: keep a small in-process cache in each instance for a few seconds.
4. **Requests for codes that don't exist** always reach the database: cache "not found" briefly, or use a Bloom filter, plus rate limiting.
5. **Many misses at once** when a popular entry expires: let one request reload it while the others wait.
6. **Storage:** [shard](../../05-databases/sharding-and-partitioning) by hash of `code`. Every query has the code, so each one goes to a single shard.
7. **Expired rows** are never deleted here: add a cleanup job, or partition by expiry date.
8. **Distance to users:** redirect from the edge with a [CDN](../../04-caching/cdn), and count clicks from its logs.

## 11. Security

- **Only `http` and `https`** are accepted, which blocks `javascript:` and `data:` links.
- **The page adds user data as text, never as HTML,** so a URL containing tags cannot run code.
- **`BASE_URL` comes from configuration,** not the `Host` header, which a client can fake.
- **Before exposing this publicly,** set `CODE_SECRET` and the database password, and add HTTPS, rate limiting, and phishing checks such as Google Safe Browsing. Without them, a public shortener is quickly used for spam. Link lookups are also open to anyone who has the code.

## 12. Code Guide

| File | Role |
|---|---|
| [`LinkController`](src/main/java/com/sysdesign/urlshortener/LinkController.java) | HTTP endpoints |
| [`LinkService`](src/main/java/com/sysdesign/urlshortener/LinkService.java) | Validation, creation, cached lookup |
| [`ShortCodes`](src/main/java/com/sysdesign/urlshortener/ShortCodes.java) | Id → 7-character code |
| [`ClickCounter`](src/main/java/com/sysdesign/urlshortener/ClickCounter.java) | Counting and saving clicks |
| [`LinkRepository`](src/main/java/com/sysdesign/urlshortener/LinkRepository.java) | SQL |
| [`index.html`](src/main/resources/static/index.html) | Web page, plain HTML and JavaScript |
| [`LinkApiTest`](src/test/java/com/sysdesign/urlshortener/LinkApiTest.java), [`RedisDownTest`](src/test/java/com/sysdesign/urlshortener/RedisDownTest.java), [`ShortCodesTest`](src/test/java/com/sysdesign/urlshortener/ShortCodesTest.java) | Tests |

**Settings** (environment variables): `BASE_URL`, `CODE_SECRET`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`.

## 13. Interview Questions

1. **Why 7 characters?**
   62⁷ is about 3.5 trillion codes, far more than the 6 billion links expected in 5 years. Six characters (57 billion) would also fit, but with less room to grow.

2. **How do you stop two users from getting the same alias?**
   The primary key decides. "Check, then insert" has a gap in which both checks pass; `INSERT ... ON CONFLICT DO NOTHING` does not.

3. **301 or 302?**
   302 if you need click counts or expiry, 301 if reducing load matters more. See section 7.

4. **Why not hash the URL?**
   A shortened hash collides, so you need checks and retries. Identical URLs would also share one link, although different users want separate expiry and counts.

5. **What happens if Redis goes down?**
   Redirects fall back to PostgreSQL and clicks are not counted. At full scale the database must survive that extra load, so use a replicated Redis, an in-process cache and load shedding.

6. **How would you generate ids in several regions?**
   Give each region its own block of ids, or use [Snowflake](../../07-distributed-systems/unique-id-generation). A 64-bit Snowflake id needs up to 11 base62 characters.

7. **How do you count clicks on a link that goes viral?**
   Avoid one row update per click. Add up in memory or Redis and save in batches; for more load, split the counter across several keys and sum them.

8. **SQL or NoSQL?**
   Access is by one key, so a key-value store fits and scales more easily. PostgreSQL handles this write rate and is simpler to start with. Storage size, not queries, is the reason to move.

9. **How would you let users edit a link?**
   Update the database, then delete the cache key. A concurrent reader can still put the old value back, so also shorten the cache lifetime.

## 14. References

- Alex Xu, *System Design Interview*, Vol. 1, chapter "Design a URL Shortener"
- RFC 9110, *HTTP Semantics* (301, 302, 410), and RFC 9457, *Problem Details for HTTP APIs*
- Black and Rogaway, *Ciphers with Arbitrary Finite Domains* (cycle walking)
- Redis documentation: *Key eviction*, *Scripting with Lua*
- PostgreSQL documentation: *INSERT ... ON CONFLICT*, *Sequences*
