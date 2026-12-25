# Level 12: performance engineering

Work in this order: define the goal, measure, find the hot spot, change one thing, measure again.

| Module | Use it to |
|---|---|
| `benchmarking/bench_harness.py` | Time code with a median and spread instead of one number |
| `benchmarking/bench_structures.py` | Compare the labs with their C counterparts |
| `profiling/profile_tools.py` | Find where time goes, and see an O(n^2) membership bug |
| `memory-optimization/memory_layouts.py` | Compare dict, dataclass, slots, tuple and array |
| `concurrency-and-async/executor_choice.py` | See what the GIL does to CPU and I/O work |
| `concurrency-and-async/async_patterns.py` | Bound concurrency and fail fast with a circuit breaker |

```powershell
python scripts/labs.py 12-performance-engineering/benchmarking/bench_structures.py
```

| Workload | Choose | Because |
|---|---|---|
| Many slow network calls | asyncio | Thousands of waits on one thread |
| Blocking libraries | Threads | The GIL is released during I/O |
| Pure Python computation | Processes | Each has its own GIL; arguments are pickled |
| Numeric arrays | NumPy or similar | Compiled loops, compact memory |

**Operational notes.** Unbounded `gather` moves the overload to your dependency: always set a
limit. Hedging cuts tail latency but adds load, so cap it and use it only for idempotent calls.
Averages hide the slow requests; report p95 and p99. Benchmarks on a laptop are noisy, so distrust
results with a large spread. They are kept out of the test suite for that reason.

**Enterprise scenario.** An endpoint that fans out to 50 services, each with 1% slow responses, is
slow for about 40% of its users (1 - 0.99^50). That is a tail-latency problem, not a CPU problem.

## Exercises (`exercises/performance_solutions.py`)

1. Compute nearest-rank percentiles.
2. Use Amdahl's law: 95% parallel code never exceeds a 20x speedup.
3. Implement hedged requests that cancel the loser.
