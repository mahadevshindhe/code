# Spring Cache Abstraction

> Status: DONE. Notes, runnable code (real Spring Framework 7 + Caffeine) and tests below.

## 1. Concept

Spring's cache abstraction adds **cache-aside behavior with annotations**. Your code declares *what* to cache; a `CacheManager` decides *where* (Caffeine, Redis, Hazelcast, JCache, ...).

```
caller ─► [Spring AOP proxy: CacheInterceptor] ─► ProductService.find(id) ─► repository
               │ key = SpEL(#id)
               └── CacheManager ─► Cache "products" (Caffeine / Redis / two-level)
```

| Annotation | Behavior |
|---|---|
| `@EnableCaching` | Turns on the proxy-based interceptor (Spring Boot auto-configures the CacheManager) |
| `@Cacheable(cacheNames, key, condition, unless, sync)` | Return the cached value if present; otherwise run the method and cache the result |
| `@CachePut(key)` | Always run the method and store the result (write-through update) |
| `@CacheEvict(key, allEntries, beforeInvocation)` | Remove one entry or the whole cache |
| `@Caching` | Combine several of the above on one method |
| `@CacheConfig` | Class-level defaults (cache names, key generator, manager) |

**Keys:** without `key`, Spring's `SimpleKeyGenerator` uses the single argument, or `SimpleKey[all args]`, or `SimpleKey.EMPTY`. With `key`, a **SpEL** expression: `#id`, `#p0`, `#user.id`, `#root.methodName`, `#result` (in `unless` and `@CachePut`).

## 2. Why It Matters for an Architect

- It is how most Spring teams add caching. Its defaults and pitfalls end up in production: proxies, keys, nulls, stampedes, serialization.
- **Swapping the provider is configuration,** so you can start with Caffeine and move to Redis or a two-level design without touching business code.
- The abstraction doesn't hide distributed-systems problems. **Consistency between instances, TTLs and invalidation are still your design work** (scenario 6).

## 3. Scenario: The Basics

[`ProductService`](src/main/java/com/sysdesign/springcache/ProductService.java) on a [`CaffeineCacheManager`](src/main/java/com/sysdesign/springcache/CaffeineConfig.java), run by [`SpringCacheDemo`](src/main/java/com/sysdesign/springcache/SpringCacheDemo.java):

```
find(1) x3                     -> database calls: 1
update(price 9.99) (@CachePut) -> find(1) returns 9.99, database calls: 2
delete(1) (@CacheEvict)        -> find(1) = null, database calls: 4
Caffeine stats for 'products'  -> hits 3, misses 2, hit rate 60%
```

`@CachePut` keeps the cache warm after an update. `@CacheEvict` removes the entry. With multiple writers, evict-on-write is the safer default (see [Caching Strategies](../caching-strategies), section 6). Enable Caffeine's `recordStats()` and export it with Micrometer: a hit ratio you don't measure isn't one you can trust.

## 4. Scenario: Keys and Nulls

```
search(q,0) x2 + search(q,1)    -> database calls: 2  (key = SimpleKey[query, page])
find(999) x3, unless null       -> database calls: 3  (misses never cached: penetration risk)
findCachingMisses(999) x3       -> database calls: 1  (null cached; give such caches a short TTL)
```

- Multi-argument methods get composite `SimpleKey`s. **Two methods sharing one cache name with the same arguments collide.** Use separate cache names or explicit keys.
- `unless = "#result == null"` stops the cache from storing "not found", but repeated lookups of missing ids then always reach the database (**cache penetration**). Caching nulls (Caffeine/Redis managers allow them by default) protects the database; use a short TTL so a newly created record shows up.
- `condition` is evaluated **before** the call (it can only use arguments); `unless` **after** (it can use `#result`).

## 5. Scenario: Self-Invocation

```
findViaSelfCall(42) x3 -> database calls: 3 (this.find() is a plain method call)
find(42) x3 via proxy  -> database calls: 1
```

Caching works by wrapping the bean in a **proxy**. A call from one method of the bean to another (`this.find()`) never passes through the proxy, so the annotation is silently ignored. This is the same trap as `@Transactional` and `@Async`. Fixes: move the cached method to another bean (best), inject the bean's own proxy (`@Lazy` self-injection), or use AspectJ weaving (`@EnableCaching(mode = ASPECTJ)`). Also, annotations on **private** methods are ignored.

## 6. Scenario: Per-Cache TTLs

```
t=0 and t=29 s -> database calls: 1
t=31 s         -> database calls: 2 (expired, reloaded)
```

The annotations have **no TTL attribute**. TTLs are configured per cache in the CacheManager: `registerCustomCache("prices", Caffeine...expireAfterWrite(30s))` here, and `RedisCacheManagerBuilder.withCacheConfiguration("prices", config.entryTtl(...))` for Redis (section 9). Every cache should be bounded (`maximumSize`) and have a TTL.

## 7. Scenario: Stampede and `sync = true`

```
@Cacheable              -> database calls: 50
@Cacheable(sync = true) -> database calls: 1
```

By default, concurrent misses on one key all run the method. With `sync = true`, Spring calls `Cache.get(key, loader)` and the provider makes the other callers wait for one load. Caffeine does this **per JVM**. `RedisCache` with sync locks only within the JVM as well, so across instances you still get one load per instance. Limits: `sync` allows a single cache, and no `unless`.

## 8. Scenario: Two-Level Cache Across Instances

[`TwoLevelCacheManager`](src/main/java/com/sysdesign/springcache/twolevel/TwoLevelCacheManager.java): a Caffeine L1 per instance plus a shared L2 (a `ConcurrentMapCacheManager` standing in for `RedisCacheManager`), and an [`InvalidationBus`](src/main/java/com/sysdesign/springcache/twolevel/InvalidationBus.java) standing in for Redis pub/sub. Two Spring contexts act as two pods:

```
A reads product 7 -> database calls 1; B reads it -> database calls 1 (served from the shared L2)
no invalidation messages -> B sees 17 right away, 12.50 after the 30 s L1 TTL
pub/sub invalidation     -> B sees 12.50 right away, 12.50 after the 30 s L1 TTL
```

- L1 gives nanosecond reads and protects Redis from hot keys. L2 gives one load per key for the whole fleet and survives deploys.
- **Every instance's L1 is a separate copy.** Without invalidation messages, B serves the old price until its L1 TTL expires. With pub/sub, B drops its copy immediately. Pub/sub is fire-and-forget, though (a pod that is restarting misses messages), so keep L1 TTLs short anyway.
- Ready-made options: Redisson `RLocalCachedMap`, Redis 6+ **client-side caching** (`CLIENT TRACKING`, used by Lettuce), JetCache, Hazelcast near cache.

## 9. Production Configuration (Spring Boot)

```yaml
spring:
  cache:
    type: redis                     # or caffeine
    cache-names: products,prices
    redis:
      time-to-live: 10m
      cache-null-values: true
      key-prefix: "v1:"             # bump on incompatible class changes
  data:
    redis:
      host: redis.internal
      timeout: 200ms
```

```java
@Bean
RedisCacheManagerBuilderCustomizer cacheTtls() {
    var json = RedisSerializationContext.SerializationPair.fromSerializer(new GenericJackson2JsonRedisSerializer());
    return builder -> builder
        .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig().entryTtl(Duration.ofMinutes(10)).serializeValuesWith(json))
        .withCacheConfiguration("prices", RedisCacheConfiguration.defaultCacheConfig().entryTtl(Duration.ofSeconds(30)).serializeValuesWith(json));
}

@Bean   // don't let a Redis outage take the service down: log and fall through to the method
CachingConfigurer cachingConfigurer() {
    return new CachingConfigurer() {
        @Override public CacheErrorHandler errorHandler() { return new LoggingCacheErrorHandler(); }
    };
}
```

For Caffeine: `spring.cache.caffeine.spec=maximumSize=10000,expireAfterWrite=10m,recordStats`, plus a `CacheManagerCustomizer<CaffeineCacheManager>` for per-cache specs. Cache metrics appear under `cache.gets`, `cache.puts` and `cache.evictions` in Actuator/Micrometer.

## 10. Pitfalls Checklist

| Pitfall | Effect | Fix |
|---|---|---|
| Self-invocation / private methods | Caching silently off | Call through another bean |
| No `-parameters` compiler flag | `key = "#id"` fails: "Null key returned for cache operation" (this module hit it) | Spring Boot's parent sets it; otherwise `<parameters>true</parameters>` in the compiler plugin, or use `#p0` |
| Mutable cached objects (Caffeine stores references) | A caller modifies the cached instance for everyone | Cache immutable objects (records), or copy |
| Default JDK serialization with Redis | Large, fragile, insecure | JSON or another explicit serializer; version the key prefix |
| `@Cacheable` + `@Transactional` on one method | Value cached even if the transaction later rolls back; evictions before commit allow stale reloads | Evict after commit (`TransactionAwareCacheManagerProxy`, `@TransactionalEventListener`) |
| Shared cache name across methods | Key collisions return the wrong type | One cache per method/result type |
| No TTL / unbounded caches | Stale data, memory exhaustion | Every cache bounded with a TTL |
| Redis outage throws from every cached method | Cache failure becomes a service outage | `CacheErrorHandler` that logs and continues; timeouts |
| Caching per-user data with keys that omit the user | Data leaks across users | Put the user/tenant in the key |

## 11. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Provider | Caffeine: fastest, per instance, lost on restart | Redis: shared, survives deploys, network hop, serialization |
| Layers | One level: simple consistency | Two levels: speed + fleet-wide sharing, needs invalidation |
| Annotations vs code | Annotations: declarative, little code | `Cache` API / Caffeine directly: explicit control (bulk loads, refresh-ahead, async) |
| Write handling | `@CacheEvict`: safe | `@CachePut`: warm, race-prone with many writers |
| Nulls | Cache them: protects the DB | Don't: new records appear immediately |

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`ProductService`](src/main/java/com/sysdesign/springcache/ProductService.java) | `@Cacheable` (key, unless, sync), `@CachePut`, `@CacheEvict` (key, allEntries), self-invocation |
| [`CaffeineConfig`](src/main/java/com/sysdesign/springcache/CaffeineConfig.java) | `CaffeineCacheManager` with defaults, per-cache TTL and stats |
| [`twolevel`](src/main/java/com/sysdesign/springcache/twolevel) | Two-level `Cache`/`CacheManager` with pub/sub invalidation |
| [`FakeTicker`](src/main/java/com/sysdesign/springcache/FakeTicker.java) | Deterministic Caffeine time |
| [`SpringCacheDemo`](src/main/java/com/sysdesign/springcache/SpringCacheDemo.java) | All scenarios |

### Run it

From `04-caching/` (needs Spring and Caffeine in the local Maven repository or network access):

```bash
mvn test -pl spring-cache-abstraction
mvn dependency:copy-dependencies -DincludeScope=runtime -pl spring-cache-abstraction
java -cp "spring-cache-abstraction/target/classes:spring-cache-abstraction/target/dependency/*" com.sysdesign.springcache.SpringCacheDemo
```

On Windows use `;` instead of `:` in the classpath.

---

## 13. Interview Questions

1. **How does `@Cacheable` work internally?**
   `@EnableCaching` registers a `CacheInterceptor` applied through an AOP proxy. On each call it computes the key (SpEL or KeyGenerator), asks the `CacheManager`'s `Cache` for a value, and either returns it or invokes the method and stores the result.

2. **Why might `@Cacheable` not work?**
   Self-invocation, private or final methods, the bean not being a Spring bean, missing `@EnableCaching`, `condition`/`unless` excluding the value, or key problems (missing `-parameters`).

3. **`@Cacheable` vs `@CachePut`?**
   `@Cacheable` skips the method on a hit. `@CachePut` always runs the method and updates the cache.

4. **How do you set a TTL with Spring Cache?**
   Not in the annotation: per cache in the provider configuration (Caffeine spec / `registerCustomCache`, `RedisCacheConfiguration.entryTtl`, `spring.cache.redis.time-to-live`).

5. **What does `sync = true` do, and what are its limits?**
   Concurrent misses on one key wait for a single load (per JVM). It works with only one cache, and doesn't support `unless`.

6. **How do you cache across multiple instances?**
   Use a shared cache (Redis) or two levels (local + Redis) with invalidation via pub/sub or client-side caching, plus short local TTLs.

7. **How do you stop a Redis outage from breaking the service?**
   A `CacheErrorHandler` that logs and falls through to the method, short client timeouts, a circuit breaker, and a database sized or protected for the fallback load.

8. **What serializer would you use with RedisCacheManager?**
   JSON (`GenericJackson2JsonRedisSerializer` with type info, or a typed `Jackson2JsonRedisSerializer` per cache), or Protobuf/Kryo for size. Version key prefixes for schema changes. Avoid JDK serialization.

9. **How do caching and transactions interact?**
   Cache operations aren't transactional. Defer puts and evictions until after commit (`TransactionAwareCacheDecorator`), or the cache can hold rolled-back data, or a reader can repopulate it before the commit.

10. **Caffeine vs Redis vs both?**
    Caffeine for hot, small, latency-critical data that can differ briefly between instances. Redis for shared state, large datasets and survival across deploys. Both when you need hot-key protection and fleet-wide reuse.

---

## 14. References

- Spring Framework reference, *Cache Abstraction*
- Spring Boot reference, *Caching* (supported providers, `spring.cache.*` properties)
- Spring Data Redis reference, *Redis Cache*
- Caffeine wiki: *Population*, *Eviction*, *Refresh*, *Statistics*
- Redis docs, *Client-side caching*; Redisson docs, *Local cached map*
