# 5. Parallel Streams

[← Gatherers](04-gatherers.md) · [Index](README.md) · [Next: Spliterators →](06-spliterators-and-custom-sources.md)

## 5.1 How it works

```
               source Spliterator
                     │ trySplit()
          ┌──────────┴──────────┐
      left half             right half        ← recursive split until chunks are small
       │ trySplit              │ trySplit        (≈ size / (4 × parallelism))
    ┌──┴──┐                 ┌──┴──┐
   leaf  leaf              leaf  leaf          ← each leaf runs the fused pipeline sequentially
    └──┬──┘                 └──┬──┘
     combine                 combine           ← combiner() / merge of partial results
          └──────────┬──────────┘
                   result
```

- Work is executed as `ForkJoinTask`s on **`ForkJoinPool.commonPool()`**, plus the calling thread.
- Common pool size = `availableProcessors() - 1` by default. Override with
  `-Djava.util.concurrent.ForkJoinPool.common.parallelism=N` (JVM-wide!).
- Containers matter: inside a container the JVM uses the **cgroup CPU limit**. A pod with `cpu: 1` gets a common pool of **parallelism 1**: parallel streams give you nothing.

## 5.2 When parallel helps: the NQ model

Speed-up is plausible when **N × Q is large** (N = elements, Q = cost per element). A rule of thumb from the JDK team: N×Q > 10 000 "simple operations" before even considering it.

| Factor | Good for parallel | Bad for parallel |
|--------|-------------------|------------------|
| Source | `ArrayList`, arrays, `IntStream.range`, `HashMap` (ok) | `LinkedList`, `Stream.iterate`, `BufferedReader.lines()`, I/O |
| Operations | Stateless, CPU-bound | `sorted`, `distinct`, `limit` on ordered streams; blocking I/O |
| Terminal | `sum`, `reduce`, `toArray`, `groupingByConcurrent` | `forEachOrdered`, `findFirst`, collect into ordered maps |
| Data | Primitives, no boxing | Many small objects, cache misses |
| Context | Batch job, CLI, dedicated JVM | Request threads in a web server (all requests share one pool) |

```java
// Good candidate: CPU-heavy, splittable, primitive
double sum = IntStream.range(0, 50_000_000).parallel()
        .mapToDouble(i -> Math.sin(i) * Math.cos(i))
        .sum();

// Bad candidate: blocking I/O on the common pool starves everything else using it
urls.parallelStream().map(httpClient::get).toList();          // DON'T
// Use mapConcurrent (24) or an executor of virtual threads instead
urls.stream().gather(Gatherers.mapConcurrent(32, httpClient::get)).toList();
```

## 5.3 Correctness in parallel

```java
// RACE: ArrayList is not thread-safe → lost updates or ArrayIndexOutOfBounds
List<Integer> out = new ArrayList<>();
IntStream.range(0, 10_000).parallel().forEach(out::add);

// Correct
List<Integer> out2 = IntStream.range(0, 10_000).parallel().boxed().toList();
```

```java
// Wrong identity → result depends on number of splits
int wrong = IntStream.rangeClosed(1, 4).parallel().reduce(10, Integer::sum); // not 20!
int right = 10 + IntStream.rangeClosed(1, 4).parallel().sum();               // 20
```

```java
// Non-associative op → nondeterministic
double bad = DoubleStream.of(data).parallel().reduce(0, (a, b) -> (a + b) / 2);
```

- Floating-point `sum()` may differ in the last bits between sequential and parallel (addition order changes). `DoubleStream.sum()` uses compensated (Kahan) summation to limit this; `BigDecimal` is exact.
- `ThreadLocal`, MDC logging context, Spring `SecurityContextHolder` and `@Transactional` context **do not propagate** into common-pool workers. Code that reads them inside a parallel stream sees nothing or stale data.

## 5.4 Running in a custom pool

```java
ForkJoinPool pool = new ForkJoinPool(8);
try {
    List<Result> results = pool.submit(() ->
            items.parallelStream().map(this::cpuHeavy).toList()
    ).get();
} finally {
    pool.shutdown();
}
```

This works because tasks forked from inside a `ForkJoinPool` worker stay in that pool. It is **implementation behaviour, not a spec guarantee**. Use it to isolate a batch job from the common pool; for I/O use virtual threads or `mapConcurrent` instead.

## 5.5 Ordering costs

```java
// Ordered parallel limit: must buffer to know which elements are "first"
list.parallelStream().filter(p).limit(10).toList();

// If any 10 will do:
list.parallelStream().unordered().filter(p).limit(10).toList();

// findAny instead of findFirst
list.parallelStream().filter(p).findAny();
```

## 5.6 Decision checklist

1. Is the work CPU-bound and is N×Q large? If not, stay sequential.
2. Does the source split well (array-backed, sized)?
3. Are all lambdas stateless and side-effect free; is reduction associative with a true identity?
4. Does anything rely on `ThreadLocal`/MDC/security/transaction context?
5. Will this run on a shared server where the common pool is also used by `CompletableFuture.supplyAsync` defaults and other parallel streams?
6. Did you **measure with JMH** on production-like hardware and container limits?

## 5.7 Alternatives

| Problem | Better than `parallelStream()` |
|---------|-------------------------------|
| Many blocking calls | `Gatherers.mapConcurrent`, `Executors.newVirtualThreadPerTaskExecutor()`, structured concurrency (`StructuredTaskScope`, preview) |
| Huge batch data | Spring Batch partitioning, Spark/Flink |
| Async pipelines with back-pressure | Project Reactor / RxJava |
| Vector math on primitives | Plain loops (auto-vectorised by C2), Vector API (incubator) |
