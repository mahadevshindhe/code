# Level 8: problem-solving patterns

| Pattern | Signal | Typical gain |
|---|---|---|
| Two pointers | Sorted input; moving one end can only help or hurt | O(n^2) to O(n) |
| Sliding window | Best contiguous range; summary updates as ends move | O(n x k) to O(n) |
| Prefix sums | Many range queries over static data | O(n) to O(1) per query |
| Greedy | An exchange argument proves the local choice safe | Exponential to O(n log n) |
| Backtracking | Enumerate or satisfy constraints | Exponential, but heavily pruned |
| Divide and conquer | Independent halves and a cheap combine step | O(n^2) to O(n log n) |

**When a pattern breaks.**
- Sliding windows over sums need non-negative values. With negatives, use prefix sums and a map
  (`count_subarrays_with_sum`).
- Greedy fails silently, giving plausible wrong answers. Coins {1, 3, 4} for 6: greedy uses 3
  coins, the optimum is 2 (level 9).
- Prefix sums assume static data. With updates, use a Fenwick or segment tree.
- Backtracking has no useful time bound, so give it a deadline or use a solver such as OR-Tools.

**Enterprise scenario.** `resources_needed` sizes a meeting-room pool or connection pool from
overlapping intervals. `apply_range_updates` turns session logs into concurrency per minute.

## Exercises (`exercises/pattern_solutions.py`)

1. Compute trapped rain water in O(1) space.
2. Find the fewest slots to run tasks when equal tasks need a cooldown.
3. List every way to split text into dictionary words. When does this blow up?
