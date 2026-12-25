# Redis Conventions

| Setting | Rate limiting | Caching |
|---|---|---|
| Persistence | Not required | Not required |
| `maxmemory` | Set, with headroom | Set to the cache size |
| Eviction | `volatile-ttl` or `noeviction` | `allkeys-lru` or `allkeys-lfu` |
| Loss of data | Buckets start full | Cache starts cold |

Use separate instances for limits and caches in production. Otherwise, a full cache can evict counters, or reject writes and affect the limiter.

Production also needs authentication (ACL), TLS, replication and monitoring of latency, memory and evictions.
