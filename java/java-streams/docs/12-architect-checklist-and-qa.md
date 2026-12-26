# 12. Architect Checklist and Q&A

[← JDK & Libraries](11-streams-in-the-jdk-and-other-libraries.md) · [Index](README.md)

## 12.1 Decision tables

### Which iteration style?

| Situation | Choose |
|-----------|--------|
| Filter/map/aggregate over an in-memory collection | Sequential stream |
| Need checked exceptions, early `return`, several mutable locals | `for` loop |
| Hot inner loop, measured to matter | `for` loop over arrays/primitives |
| CPU-heavy, large N, splittable source, batch context | Parallel stream (after JMH) |
| Many blocking remote calls | `Gatherers.mapConcurrent` / virtual threads |
| Asynchronous, event-driven, back-pressure, timeouts | Reactor / RxJava |
| Millions of DB rows, restartable | Spring Batch / keyset pagination |
| Millions of DB rows, one-off export in one transaction | Spring Data / JPA `Stream<T>` with fetch size + projection |
| Unbounded event streams across services | Kafka Streams / Flink |

### Which collector or gatherer?

| Want | Use |
|------|-----|
| Unmodifiable list | `toList()` |
| Lookup map | `toMap(k, identity())` + merge if keys may repeat |
| Grouped lists / counts / sums | `groupingBy(k, downstream)` |
| Yes/no split | `partitioningBy` |
| Two aggregates, one pass | `teeing` |
| Chunks / batches | `Gatherers.windowFixed` |
| Moving window | `Gatherers.windowSliding` |
| Running total | `Gatherers.scan` |
| Distinct by key, take-until, sessionise | Custom `Gatherer` |

## 12.2 Code review checklist

**Correctness**
- [ ] No side effects in `map`/`filter`/`peek`; no writes to shared state from lambdas.
- [ ] `toMap` has a merge function where keys can repeat; null values handled.
- [ ] `reduce` identity is a real identity; operator is associative.
- [ ] `Optional` never `.get()` without check; no `Optional` fields/params.
- [ ] Ordering assumptions explicit (`forEachOrdered`, `LinkedHashMap::new`, `sorted`).
- [ ] Mutable result expected? `toList()` is unmodifiable.

**Resources**
- [ ] Every I/O/DB stream in try-with-resources, or ownership documented.
- [ ] DB streams consumed inside the transaction that opened them, never returned out of a `@Transactional` boundary.
- [ ] Fetch size configured; persistence context bounded (projection / detach / clear / `StatelessSession`).

**Performance**
- [ ] Filter before sort; `min/max` instead of `sorted().findFirst()`; `anyMatch` instead of `count() > 0`.
- [ ] Primitive streams for numeric work.
- [ ] No `parallelStream()` in request paths or with blocking I/O; parallel use justified with JMH.
- [ ] No N+1 hidden in `flatMap(e -> e.getLazyCollection().stream())`.
- [ ] Aggregation that the DB can do is done in SQL.

**Readability**
- [ ] Pipelines ≤ ~6 stages; complex lambdas extracted to named methods.
- [ ] Predicates named (`isOverdue`, `isEligible`).
- [ ] Loop used where it reads better.

## 12.3 Interview / review Q&A

**Q1. What makes streams lazy, and why does it matter?**
Intermediate ops only build a pipeline description; the terminal op pulls elements through fused stages. This enables short-circuiting (infinite sources), single-pass processing of multiple ops, and skipping work (`count()` on a `SIZED` stream doesn't run `map`).

**Q2. Difference between `Stream.toList()`, `Collectors.toList()` and `Collectors.toUnmodifiableList()`?**
`toList()` *(16)*: unmodifiable, allows nulls. `Collectors.toList()`: unspecified mutability (an `ArrayList` in practice). `toUnmodifiableList()` *(10)*: unmodifiable, throws NPE on nulls.

**Q3. `map` vs `flatMap` vs `mapMulti`?**
One-to-one; one-to-many where the function returns a stream; one-to-many by pushing into a consumer without creating a stream per element (cheaper for small/conditional fan-out, handy for filter+cast and recursion).

**Q4. Why can `Collectors.toMap` throw even when keys are unique?**
`HashMap.merge` rejects null values with an NPE.

**Q5. What is a Gatherer and when would you write one?**
A custom intermediate op *(24)* with private state, optional finisher and combiner, and the ability to short-circuit. Use it for windows, running state, dedupe by key, sessionisation, rate limiting, bounded concurrent mapping — anything that needs state across elements but should still emit a stream.

**Q6. When does a parallel stream make things slower?**
Small N or cheap per-element work, poorly splitting sources (`LinkedList`, `iterate`, I/O), ordered stateful ops (`limit`, `sorted`, `distinct`), boxing, blocking calls, container CPU limits of 1–2 cores, and contention with other users of the common pool.

**Q7. Which pool do parallel streams use, and how do you isolate them?**
`ForkJoinPool.commonPool()`. Submitting the terminal operation from inside a custom `ForkJoinPool` keeps the work in that pool (implementation behaviour). For I/O, don't use parallel streams at all.

**Q8. Why must a Spring Data `Stream<T>` method be called inside a transaction?**
The stream is backed by an open JDBC `ResultSet`. Without a transaction the connection would be released after the method returns; Spring detects this and throws `InvalidDataAccessApiUsageException`.

**Q9. You stream 10 M rows from PostgreSQL with JPA and still get an OOM. Why?**
(a) Fetch size not set or autocommit on, so pgJDBC loads everything. (b) Entities accumulate in the persistence context. (c) A terminal `toList()`/`sorted()`/`groupingBy` buffers everything. Fix: fetch size + transaction, projection or `detach`/`clear`/`StatelessSession`, incremental consumption.

**Q10. How do Spring Boot auto-configurations apply all `XxxCustomizer` beans?**
They inject `ObjectProvider<XxxCustomizer>` and call `orderedStream().forEach(c -> c.customize(builder))`, so customizers run in `@Order` order and missing beans are fine.

**Q11. Stream vs Reactor `Flux`?**
Pull, synchronous, single-use, no time dimension vs push, asynchronous, back-pressured, re-subscribable, with time-based operators. Bridging: `Flux.fromStream(Supplier)` (closes the stream) with `subscribeOn(boundedElastic)` for blocking sources; `Flux.toStream()` blocks.

**Q12. How do you handle checked exceptions in a pipeline?**
Wrap into unchecked (`UncheckedIOException`) at the call site or via an adapter; or map to a `Result`/`Try` value and partition successes and failures; or use a loop when the exception must propagate.

**Q13. Is `peek` safe for logging?**
For debugging yes, but it may not run (e.g. `count()` on a sized stream) and its order across threads is undefined. Never put business logic in it.

**Q14. Explain `Spliterator` characteristics and one optimisation they enable.**
`SIZED` lets `toArray`/`toList` allocate exact arrays and lets `count()` skip traversal; `DISTINCT` makes `distinct()` a no-op; `SORTED` makes `sorted()` a no-op; `ORDERED` forces order-preserving (more expensive) parallel algorithms.

**Q15. How would you design an API that returns a lazily-read file or DB stream?**
Either document "caller must close" and return a `Stream` with an `onClose` handler, or—safer—take a `Function<Stream<T>, R>` callback and own the resource inside (the `JdbcTemplate`/`TransactionTemplate` style).

**Q16. How do you avoid N+1 remote calls when composing data from several microservices?**
Collect ids from the primary list, make one batch call per downstream service, index the responses with `toMap`/`groupingBy`, then assemble in a single `map` pass (in-memory hash join).

**Q17. What's wrong with `list.stream().sorted().findFirst()`?**
It's O(n log n) and allocates; `min(comparator)` is O(n).

**Q18. When is `distinct()` expensive?**
On ordered parallel streams, because it must keep the first occurrence; `unordered().distinct()` or `Collectors.toSet()` is cheaper. It also buffers all seen elements in a `HashSet`.

**Q19. How do you get every intermediate state of an event-sourced aggregate?**
`events.stream().gather(Gatherers.scan(() -> Aggregate.empty(id), Aggregate::apply))`.

**Q20. How do you batch DB writes from a stream?**
`stream.gather(Gatherers.windowFixed(n)).forEach(repo::saveAll)` with JDBC batching enabled (`hibernate.jdbc.batch_size`), plus `flush()`/`clear()` per batch when using JPA.
