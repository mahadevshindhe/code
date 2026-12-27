# Lab 06: Second-Level Cache and Batching

**Read first:** [Concurrency and caching](../../docs/05-concurrency-and-caching.md) · **Database:** H2 · **Run:** `mvn test -pl lab-06-caching-batching` from `labs/`

## Objective

See what the second-level cache saves, how it goes stale, and why the id strategy decides insert speed.

## What the tests show

- Two lookups in different sessions cost one statement.
- A change made outside Hibernate is **not** seen until the entry is evicted.
- A bulk `update` does not change entities already loaded.
- Inserting 200 rows: fewer than 20 prepared statements with sequence ids, 200 or more with identity ids.

The count is of statements *prepared*. Batching reuses one prepared statement for many rows.

## Exercises

1. Set `BATCH_SIZE` to 1 and compare the counts.
2. Cache the query `from Country` with `hibernate.cache.use_query_cache` and `setCacheable(true)`. Then insert a country and check for a hit.
3. Give the cache a 5-second expiry through a Caffeine `application.conf`.

## Break it

- Remove `@Cacheable` and `@Cache` from `Country`. Which assertions fail?
- Set `allocationSize` to 1. What happens to the statement count?

## Architect questions

1. Four application instances each use a local cache. What do users see after an update?
2. Which entities in your current system meet all the caching conditions?
3. Your schema uses identity columns and imports are slow. What are the options?
