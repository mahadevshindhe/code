# Level 2: complexity analysis

| Module | Shows |
|---|---|
| `concepts/master_theorem.py` | Tight bounds for `T(n) = a T(n/b) + n^d log^k n` |
| `concepts/amortized_analysis.py` | Doubling costs O(1) amortized per append, fixed increments O(n) |
| `concepts/empirical_complexity.py` | Estimating the growth exponent from measurements |

**Recurrences in one line.** Compare leaf work `n^log_b(a)` with root work `n^d`: the larger
wins, and a tie adds a log factor.

**Trade-offs.** Amortized is not worst case: one append in a doubling array still copies
everything, which shows up at p99.9. Big O hides constants; radix sort and merge sort differ by
several times in the level 12 benchmark for reasons Big O does not explain.

**Enterprise scenario.** A nightly job takes 20 minutes on 1M rows. An exponent near 1 means
about 3 hours at 10M rows; near 2 means about 33 hours. Measure at three sizes before buying
hardware.

## Exercises

1. Decide whether any pair sums to a target in O(n^2), in O(n) on sorted input, and in O(n) with
   extra space. Count operations and confirm the exponents. (`exercises/complexity_solutions.py`)
