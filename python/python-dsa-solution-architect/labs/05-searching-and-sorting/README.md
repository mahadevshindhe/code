# Level 5: searching and sorting

| Algorithm | Time | Space | Stable | Notes |
|---|---|---|---|---|
| Insertion | O(n^2), O(n) if nearly sorted | O(1) | Yes | Best for tiny runs |
| Merge | O(n log n) | O(n) | Yes | Predictable; the basis of external sorting |
| Quick (3-way, random pivot) | O(n log n) expected | O(log n) typical | No | Fast in practice; duplicates are cheap |
| Heap | O(n log n) | O(1) | No | Guaranteed bound, poor locality |
| Counting | O(n + range) | O(range) | n/a | Small integer ranges only |
| Radix | O(n x bytes) | O(n) | Yes | Fixed-width keys |
| Bucket | O(n) expected | O(n) | Yes | Needs an even spread |
| External merge | O(n log n) plus disk passes | Bounded | Yes | Data larger than memory |

The implementations copy their input, so they use O(n) extra space whatever the table says about
the algorithm itself.

- `searching/binary_search.py`: `first_true` searches any monotonic predicate, not just arrays.
- `sorting/`: comparison and linear-time sorts.
- `external-sorting/external_sort.py`: sorted runs, then a k-way merge with bounded open files.

**Operational notes.** External sorting needs free disk about equal to the input, and its speed
is set by sequential I/O. More memory per run means fewer passes. The output appears only after
the sort succeeds, so a failure never leaves half a file. Use `sorted` in real code.

**Enterprise scenario.** "What is the smallest fleet that meets the SLO?" is a binary search over
load-test runs: about 7 tests instead of 100.

## Exercises (`exercises/searching_sorting_solutions.py`)

1. Find the k-th smallest item without fully sorting.
2. Merge overlapping maintenance windows.
3. Find the smallest daily capacity that ships ordered batches within D days.
