# Java Streams: Notes for Advanced Developers and Architects

Notes on the **`java.util.stream`** API: how it works inside, every operation and collector worth knowing, Gatherers, parallelism, custom sources, performance, and how **Spring Boot, Spring Data, Hibernate/JPA, Spring Batch, Reactor and the JDK** use streams.

Versions: **Java 21–25+** (Gatherers are final since Java 24, JEP 485), **Spring Boot 3.x/4.x**, **Spring Framework 6.x/7.x**, **Hibernate 6.x/7.x**, Jakarta Persistence 3.1/3.2.
Each feature is tagged with the Java version that introduced it, e.g. `toList()` *(16)*.

---

## Reading order

| # | File | What it covers |
|---|------|----------------|
| 1 | [01-stream-fundamentals.md](01-stream-fundamentals.md) | Pipeline model, laziness, sources, stream flags, ordering, short-circuiting, single use, `onClose` |
| 2 | [02-intermediate-and-terminal-operations.md](02-intermediate-and-terminal-operations.md) | Every operation: `map`/`flatMap`/`mapMulti`, `takeWhile`, `sorted`, `reduce`, primitive streams, `Optional` |
| 3 | [03-collectors.md](03-collectors.md) | `groupingBy`, `partitioningBy`, `toMap` merge rules, downstream collectors, `teeing`, writing a custom `Collector` |
| 4 | [04-gatherers.md](04-gatherers.md) | Java 24 `Gatherer`: windows, `fold`, `scan`, `mapConcurrent`, writing custom gatherers |
| 5 | [05-parallel-streams.md](05-parallel-streams.md) | Fork/Join, splitting, the common pool, associativity, when parallel helps and when it hurts |
| 6 | [06-spliterators-and-custom-sources.md](06-spliterators-and-custom-sources.md) | `Spliterator`, `StreamSupport`, paginated API sources, I/O-backed streams, resource handling |
| 7 | [07-functional-patterns-and-exceptions.md](07-functional-patterns-and-exceptions.md) | Checked exceptions, `Try`/`Result` types, `Optional` chains, recursion, sealed types + pattern matching in pipelines |
| 8 | [08-performance-and-pitfalls.md](08-performance-and-pitfalls.md) | Cost model, boxing, stateful ops, JMH, debugging, catalog of anti-patterns |
| 9 | [09-streams-in-spring-boot.md](09-streams-in-spring-boot.md) | Spring Data `Stream<T>`, `Streamable`, `Window`, `JdbcClient`, `ObjectProvider.stream()`, streaming HTTP responses, Spring Batch, Reactor |
| 10 | [10-streams-in-hibernate-and-jpa.md](10-streams-in-hibernate-and-jpa.md) | `getResultStream()`, `ScrollableResults`, fetch size per driver, `StatelessSession`, memory control |
| 11 | [11-streams-in-the-jdk-and-other-libraries.md](11-streams-in-the-jdk-and-other-libraries.md) | JDK APIs that return streams, Jackson, Kafka, Vavr, Guava, jOOQ, MongoDB |
| 12 | [12-architect-checklist-and-qa.md](12-architect-checklist-and-qa.md) | Decision tables, review checklist, interview Q&A |

---

## The core idea in one picture

```
 SOURCE                 INTERMEDIATE OPS (lazy, fused)              TERMINAL OP (eager)
┌──────────┐   ┌────────┐   ┌──────┐   ┌────────┐   ┌──────────┐   ┌──────────────────┐
│Collection│──►│ filter │──►│ map  │──►│ sorted │──►│ gather   │──►│ collect / reduce │
│Array, I/O│   │stateless│  │      │   │STATEFUL│   │ (24)     │   │ forEach / find   │
│Spliterator│  └────────┘   └──────┘   └───┬────┘   └──────────┘   └──────────────────┘
└──────────┘                               │ barrier: buffers all
                                           │ upstream elements
Nothing runs until the terminal op is called. Then elements are PULLED one at a time
through the fused chain of stages (vertical processing), not stage by stage.
```

- A **stream is not a data structure**. It is a one-shot description of a computation over a source.
- **Intermediate ops** build a linked list of pipeline stages. The **terminal op** walks the source through a `Spliterator` and pushes each element through a chain of `Sink`s.
- **Stateless** ops (`filter`, `map`) process one element at a time. **Stateful** ops (`sorted`, `distinct`) may have to see the whole input before emitting anything.
- **Short-circuiting** ops (`findFirst`, `anyMatch`, `limit`, `takeWhile`) can stop early, which makes infinite streams usable.

## Ten things to remember

1. Streams are **lazy** and **single-use**. A second terminal op throws `IllegalStateException`.
2. Prefer **side-effect-free** lambdas. Use `collect`/`reduce`, never `forEach` into a shared list.
3. `Stream.toList()` *(16)* returns an **unmodifiable** list that allows nulls. `Collectors.toList()` gives no guarantee about mutability.
4. `Collectors.toMap` throws on **duplicate keys** and on **null values**. Always think about the merge function.
5. Use **primitive streams** (`IntStream`, `mapToLong`, `sum()`) for numeric work to avoid boxing.
6. Use **Gatherers** *(24)* for windows, running totals, deduplication by key and bounded-concurrency I/O instead of hacks with external state.
7. **Parallel streams** share the JVM-wide common `ForkJoinPool`. Never block in them, never use them in request-handling code without measuring.
8. Streams over **I/O or DB cursors must be closed**: `try (Stream<X> s = ...) { }`.
9. Spring Data / JPA `Stream<T>` results need an **open transaction** and a **driver fetch size** that actually streams. Otherwise you load the whole table.
10. Streams are a tool for **data transformation**, not for control flow. A plain loop is fine when it is clearer.
