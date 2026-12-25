# Complexity cheatsheet

## Python built-ins (average case)

| Operation | `list` | `deque` | `dict` / `set` | `heapq` |
|---|---|---|---|---|
| Index | O(1) | O(n), O(1) at the ends | n/a | O(1) for the minimum |
| Membership | O(n) | O(n) | O(1) | O(n) |
| Add at the end | O(1) amortized | O(1) | O(1) amortized | O(log n) |
| Add at the front | O(n) | O(1) | n/a | n/a |
| Remove at the front | O(n) | O(1) | n/a | O(log n) |

## Lab structures

| Structure | Search | Insert | Delete | Worst case |
|---|---|---|---|---|
| Hash table | O(1) | O(1) | O(1) | O(n) |
| Binary search tree | O(log n) | O(log n) | O(log n) | O(n) |
| AVL tree, B-tree | O(log n) | O(log n) | O(log n) | O(log n) |
| Trie (key length L) | O(L) | O(L) | O(L) | O(L) |
| Bloom filter (k hashes) | O(k) | O(k) | Not supported | O(k) |

## Practical input limits for about one second of pure Python

| Complexity | n |
|---|---|
| O(n) | 10,000,000 |
| O(n log n) | 500,000 |
| O(n^2) | 3,000 |
| O(n^3) | 200 |
| O(2^n) | 23 |
| O(n!) | 10 |

## Latency, order of magnitude

| Operation | Time |
|---|---|
| Main memory reference | 100 ns |
| SSD random read | 100 us |
| Round trip within a data center | 500 us |
| Round trip between continents | 150 ms |
