"""Compare lab implementations with their standard library counterparts.

python scripts/labs.py 12-performance-engineering/benchmarking/bench_structures.py
"""

import bisect
import heapq
import random

from avl_tree import AVLTree
from bench_harness import compare
from bloom_filter import BloomFilter
from comparison_sorts import heap_sort, merge_sort, quick_sort
from hash_tables import ChainedHashMap, OpenAddressingHashMap
from heaps import MinHeap
from linear_sorts import radix_sort


def main(n: int = 5_000) -> None:
    rng = random.Random(0)
    values = [rng.randrange(n * 10) for _ in range(n)]

    print(f"\nSort {n:,} integers")
    compare(
        {
            "sorted (Timsort, C)": lambda: sorted(values),
            "merge_sort": lambda: merge_sort(values),
            "quick_sort": lambda: quick_sort(values),
            "heap_sort": lambda: heap_sort(values),
            "radix_sort": lambda: radix_sort(values),
        }
    )

    ordered, as_set, tree = sorted(values), set(values), AVLTree(values)
    chained: ChainedHashMap[int, int] = ChainedHashMap()
    probing: OpenAddressingHashMap[int, int] = OpenAddressingHashMap()
    bloom = BloomFilter(n)
    for value in values:
        chained[value] = probing[value] = value
        bloom.add(str(value))
    probe = values[n // 2]
    print(f"\nOne lookup among {n:,} items")
    compare(
        {
            "set (C)": lambda: probe in as_set,
            "bisect (C)": lambda: bisect.bisect_left(ordered, probe),
            "ChainedHashMap": lambda: probe in chained,
            "OpenAddressingHashMap": lambda: probe in probing,
            "AVLTree": lambda: probe in tree,
            "BloomFilter": lambda: str(probe) in bloom,
            "list scan (C)": lambda: probe in values,
        }
    )

    def drain_min_heap() -> None:
        heap = MinHeap(values)
        while heap:
            heap.pop()

    def drain_heapq() -> None:
        heap = values[:]
        heapq.heapify(heap)
        while heap:
            heapq.heappop(heap)

    print(f"\nBuild and drain a heap of {n:,}")
    compare({"MinHeap": drain_min_heap, "heapq (C)": drain_heapq})


if __name__ == "__main__":
    main()
