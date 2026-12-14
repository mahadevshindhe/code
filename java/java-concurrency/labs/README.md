# Java Concurrency for Java Solution Architects — Coding Labs

Hands-on labs for the 120 topics in [`../docs`](../docs/README.md). Each lab is a package of reference solutions plus a JUnit test class that states what "correct" means. The tests are the exercises.

## Prerequisites

- **Labs 01–09:** JDK 25+ (uses `ScopedValue`, final in 25) and Maven 3.9+
- **Lab 10:** exactly **JDK 26** (structured concurrency is a preview API; preview code only runs on the JDK release it was compiled for)

```bash
cd labs
mvn test                                            # labs 01-09: 60 tests, ~15 s
mvn test -Dtest='Lab03*'                            # one lab
cd lab-10-structured-concurrency && mvn test        # lab 10 (JDK 26)
```

## How to work through a lab

1. Read the docs topics for the lab.
2. Read the lab's test class: each test is one requirement.
3. Delete (or rename) the solution class's method bodies, and implement them yourself until the tests pass.
4. Compare with the reference solution (`git diff` / `git checkout` restores it), then do the "break it" experiments below: seeing a test fail for the right reason is half the lesson.

## Labs

| Lab | Topics | Code (`src/main/java/com/examples/concurrency/…`) | What the tests prove |
|---|---|---|---|
| 01 Threads & interruption | 3–8 | `lab01/QueueWorker`, `ThreadStates` | worker stops on interrupt and restores the flag; thread reaches NEW/WAITING/BLOCKED/TIMED_WAITING/TERMINATED; handler sees uncaught exceptions; `InterruptedException` clears the flag |
| 02 Memory model | 11–17 | `lab02/StopFlag`, `Config`, `ConfigHolder`, `LazySingletons` | volatile stop flag is seen; immutable config with defensive copies; lock-free copy-on-write updates lose nothing; holder and DCL singletons created exactly once under 32-thread contention |
| 03 Locks & deadlock | 21–27 | `lab03/TransferService`, `DeadlockDetector`, `BoundedBuffer`, `Point` | naive transfers deadlock (forced deterministically) and `ThreadMXBean` detects it; `lockInterruptibly` escapes it; lock ordering never deadlocks and conserves money; `tryLock` gives up; `Condition`-based buffer blocks when full; `StampedLock` reads never torn |
| 04 Atomics & lock-free | 33–38 | `lab04/CasCounter`, `TreiberStack`, `RequestStats`, `VersionedBox` | VarHandle CAS loop loses no increments (prints retry count); Treiber stack never loses or duplicates; `LongAdder`/`LongAccumulator` stats; stamped reference detects ABA |
| 05 Synchronizers & collections | 41–52 | `lab05/ConcurrencyLimiter`, `WordCounter`, `Pipeline`, `StartingGate` | semaphore bulkhead caps concurrency and rejects on timeout; get-then-put loses counts while `merge` doesn't; bounded producer–consumer with poison pills; latch, barrier and phaser semantics |
| 06 Executors & Fork/Join | 56–68 | `lab06/BoundedExecutors`, `ParallelSum`, `FirstResult` | admission order core → queue → max → reject; `CallerRunsPolicy` back-pressure; named threads; `submit` hides exceptions until `get`; two-phase shutdown interrupts stuck work; Fork/Join sum; completion-order results |
| 07 CompletableFuture | 71–78 | `lab07/BestPriceAggregator`, `Pipelines` | scatter-gather with per-call timeouts degrades instead of failing; compose vs combine; unwrapping `CompletionException`; `cancel(true)` does **not** interrupt the task |
| 08 Virtual threads & scoped values | 83–89, 94 | `lab08/VirtualThreadFanOut`, `RequestContext` | 10,000 blocking tasks on virtual threads with never more than 10 concurrent "DB" calls; 100,000 virtual threads start cheaply; `ScopedValue` bindings are scoped and nestable |
| 09 Capstone | 47, 110, 114, 115 | `lab09/SingleFlightCache`, `TokenBucket` | 100 concurrent misses → exactly 1 load; failed loads evicted and retried; token bucket bursts, refills with a fake clock, never over-grants under contention |
| 10 Structured concurrency | 90 | `lab-10-structured-concurrency/…/UserDashboard` | all-or-nothing fan-out; one failure interrupts the sibling before `join()` returns; hedged "first success wins" cancels losers; scope deadline |

## Break-it experiments

| Lab | Change | Expected |
|---|---|---|
| 02 | remove `volatile` from `StopFlag.running` and run `StopFlag.main` | often hangs: the JIT hoisted the read (may depend on JDK/CPU) |
| 02 | remove `volatile` from `LazySingletons.dclInstance` | tests still pass on x86: proof that tests can't show JMM bugs (topic 95); this is a job for jcstress |
| 03 | make `transfer` call `transferNaive` | ordered-transfer test hangs until `@Timeout` fails it |
| 03 | replace `while` with `if` in `BoundedBuffer` | latent bug: correct until a spurious wake-up or a second consumer arrives |
| 05 | switch `WordCounter.add` to `addRacy` | exact-count assertion fails |
| 06 | use `new LinkedBlockingQueue<>()` in `newBoundedPool` | admission test fails: pool never grows past core, never rejects |
| 07 | drop the executor argument from `supplyAsync` | tests pass, but the "hung" vendor now blocks a common-pool thread |
| 08 | remove the semaphore from `VirtualThreadFanOut` | peak concurrent DB calls jumps into the thousands |
| 09 | use `computeIfAbsent(key, k -> loader.apply(k))` storing values | the load runs under the CHM bin lock, blocking other keys in the same bin; and failures aren't retried |
| 09 | use `get` + `set` instead of `compareAndSet` in `TokenBucket` | contention test over-grants |

## Findings from building these labs

- **`get`-then-`put` on `ConcurrentHashMap` lost ~37% of increments** with 8 threads (100,640 of 160,000 counted). Thread-safe methods don't compose into thread-safe operations.
- **`CompletableFuture.cancel(true)` ignores the interrupt flag**: the test proves the task ran to the end after the future reported cancelled.
- **Removing `volatile` from the DCL field didn't fail any test on x86**: some JMM bugs are invisible to ordinary tests on strong-memory hardware.
- **Structured concurrency API names moved between JDK 25 and 26** (e.g. `anySuccessfulResultOrThrow` → `anySuccessfulOrThrow`): pin preview code to one JDK and expect edits on upgrade.
