# Level 3: linear data structures

| Module | Operations | Use when | Avoid when |
|---|---|---|---|
| `arrays-strings/dynamic_array.py` | Index O(1), append O(1) amortized, insert O(n) | Default choice: contiguous and cache-friendly | Frequent inserts at the front |
| `arrays-strings/string_algorithms.py` | Run-length O(n), palindrome O(n^2) | Sorted, low-cardinality columns | Runs are short |
| `linked-lists/singly_linked_list.py` | Reverse and cycle detection, O(1) space | You already hold the node | You need indexing or locality |
| `linked-lists/lru_cache.py` | Get and put O(1) | Recently used means likely to be reused | Scans would flush the working set |
| `stacks-queues/stacks_and_queues.py` | `MinStack`, `RingBuffer`, `TwoStackQueue`, window maximum | Bounded buffers, undo, rolling metrics | Several threads share it (use `queue.Queue`) |

**Operational notes.** An unbounded queue turns overload into memory exhaustion and rising
latency. `RingBuffer.put` returning `False` is backpressure: the caller must slow down or shed
load. Use `collections.deque` and `functools.lru_cache` in real code.

**Enterprise scenario.** A telemetry agent buffers events in a ring buffer while the collector is
down, so an outage downstream cannot exhaust memory on every host.

## Exercises (`exercises/linear_solutions.py`)

1. Check that brackets nest correctly.
2. Evaluate reverse Polish notation and reject malformed input.
3. For each day, count the days until a warmer one, in O(n).
