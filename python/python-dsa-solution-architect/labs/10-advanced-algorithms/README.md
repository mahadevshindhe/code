# Level 10: advanced algorithms

| Module | Cost | Use when |
|---|---|---|
| `string-matching`: KMP | O(n + m) worst | Streaming input, guaranteed bound |
| `string-matching`: Rabin-Karp | O(n + m) expected | Rolling fingerprints, deduplication |
| `string-matching`: Aho-Corasick | O(n + matches) | Thousands of patterns at once |
| `union-find` | Almost O(1) amortized | Connectivity that only grows |
| `bit-manipulation`: `BitmapIndex` | O(rows / word size) per filter | Low-cardinality analytics filters |
| `randomized`: reservoir sample | O(n), O(k) space | Uniform sample of an endless stream |
| `randomized`: Count-Min | O(depth), fixed space | Heavy hitters; never undercounts |
| `randomized`: HyperLogLog | O(1), 16 KiB | Distinct counts within about 1% |
| `randomized`: Miller-Rabin | O(rounds x log^3 n) | Primality; error at most 4^-rounds |
| `randomized`: set cover, vertex cover | Polynomial | NP-hard, and a known bound is enough |

**Trade-offs.** Sketches exchange exactness for fixed memory and easy merging across shards. Do
not use them for billing or anything audited. Count-Min's error is relative to the *total*, so its
estimates of rare items are meaningless.

**Enterprise scenario.** Daily unique visitors per region: each region keeps a HyperLogLog, and
merging them gives the global count without moving user ids between regions.

## Exercises (`exercises/advanced_solutions.py`)

1. Find the shortest string whose repetition forms the input.
2. Redact many secrets from a log line in one pass, including overlapping ones.
3. Merge customer accounts that share any identifier, even indirectly.
