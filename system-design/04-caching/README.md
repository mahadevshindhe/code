# Module 04 – Caching

How to make reads cheap without serving wrong data: which caching pattern fits which data (strategies), what to keep when memory is full (eviction), how to share a cache across a fleet (Redis), how to cache at the edge of the internet (CDN), and how Spring wires it all into an application (cache abstraction). Each topic has detailed notes (`README.md`) and runnable Java 21 examples with JUnit 5 tests.

Four topics use only the JDK: a miniature Redis that speaks the real RESP protocol over TCP, trace-driven eviction simulations measured against the optimal policy, and a CDN model with edge PoPs, an origin shield and signed URLs. The Spring topic uses real **Spring Framework 7 + Caffeine**.

| # | Topic | What you'll be able to do | Demo class |
|---|---|---|---|
| 1 | [Caching Strategies](caching-strategies) | Choose cache-aside, read/write-through, write-behind or refresh-ahead; close stale-set races; prevent stampedes and miss storms | `com.sysdesign.caching.StrategiesDemo` |
| 2 | [Cache Eviction Policies](cache-eviction-policies) | Pick LRU, LFU, SLRU or W-TinyLFU for a workload; size a cache from its hit-ratio curve; understand Redis eviction and expiry | `com.sysdesign.eviction.EvictionDemo` |
| 3 | [Distributed Cache with Redis](distributed-cache-redis) | Use Redis well: pipelining, locks with fencing, Cluster hash slots, and what async replication can lose | `com.sysdesign.redis.RedisDemo` |
| 4 | [CDN](cdn) | Design cache keys and `Cache-Control` headers, use tiered caching, stale-if-error, purging by tag, and signed URLs | `com.sysdesign.cdn.CdnDemo` |
| 5 | [Spring Cache Abstraction](spring-cache-abstraction) | Apply `@Cacheable` and friends correctly, configure Caffeine and Redis, and build a two-level cache with invalidation | `com.sysdesign.springcache.SpringCacheDemo` |

**Suggested order:** 1 → 2 → 3 → 5 → 4. Patterns first, then the in-memory mechanics, then the distributed cache, then putting it together in Spring. The CDN applies the same ideas at the edge of the network.

## Where caches sit

```
browser cache ─► CDN edge ─► origin shield ─► reverse proxy cache ─► app (L1 Caffeine) ─► Redis (L2) ─► database (buffer pool)
   max-age        s-maxage      tiered          micro-cache            @Cacheable          RedisCacheManager
```

Every layer has the same three questions: **what is the key, how long is it fresh, and how is it invalidated?**

## Build and run

Requires JDK 21+ and Maven 3.9+. From this folder:

```bash
mvn test                                   # build all five topics and run every test
mvn test -pl cdn                           # one topic only
java -cp caching-strategies/target/classes com.sysdesign.caching.StrategiesDemo
```

Swap in any JDK-only topic and demo class from the table above. The Spring topic needs its dependencies on the classpath; see its [Run it](spring-cache-abstraction/README.md#run-it) section.

## Layout

```
04-caching/
├── pom.xml                         # parent: Java 21, JUnit 5
└── <topic>/
    ├── README.md                   # notes: concept, scenarios, trade-offs, interview Q&A
    ├── pom.xml
    └── src/
        ├── main/java/com/sysdesign/<topic>/   # one package per scenario + a *Demo runner
        └── test/java/com/sysdesign/<topic>/   # JUnit tests for every scenario
```
