"""Lab 08 - Memory model, GC and performance (docs Level 8, topics 75-84)."""
from __future__ import annotations

import cProfile
import dis
import io
import pstats
import tracemalloc
import weakref
from collections import OrderedDict
from typing import Callable, Hashable


class LRUCache:
    """O(1) LRU on OrderedDict (move_to_end / popitem(last=False))."""

    def __init__(self, capacity: int) -> None:
        if capacity < 1:
            raise ValueError("capacity must be >= 1")
        self.capacity = capacity
        self._data: OrderedDict = OrderedDict()
        self.hits = self.misses = 0

    def get(self, key: Hashable, default=None):
        if key not in self._data:
            self.misses += 1
            return default
        self.hits += 1
        self._data.move_to_end(key)
        return self._data[key]

    def put(self, key: Hashable, value) -> None:
        self._data[key] = value
        self._data.move_to_end(key)
        if len(self._data) > self.capacity:
            self._data.popitem(last=False)

    def __len__(self) -> int:
        return len(self._data)

    def __contains__(self, key) -> bool:
        return key in self._data


class Image:
    def __init__(self, name: str) -> None:
        self.name = name


class ImageRegistry:
    """Weak cache: entries vanish when nobody else holds the object, so the cache can't leak."""

    def __init__(self, loader: Callable[[str], Image]) -> None:
        self._loader = loader
        self._cache: weakref.WeakValueDictionary[str, Image] = weakref.WeakValueDictionary()

    def get(self, name: str) -> Image:
        img = self._cache.get(name)
        if img is None:
            img = self._loader(name)
            self._cache[name] = img
        return img

    def __len__(self) -> int:
        return len(self._cache)


class Node:
    """Parent links are weak so a tree doesn't form reference cycles."""

    def __init__(self, value) -> None:
        self.value = value
        self.children: list[Node] = []
        self._parent: weakref.ref[Node] | None = None

    @property
    def parent(self) -> Node | None:
        return self._parent() if self._parent else None

    def add(self, child: Node) -> Node:
        child._parent = weakref.ref(self)
        self.children.append(child)
        return child


class PointDict:
    def __init__(self, x: float, y: float) -> None:
        self.x, self.y = x, y


class PointSlots:
    __slots__ = ("x", "y")

    def __init__(self, x: float, y: float) -> None:
        self.x, self.y = x, y


def allocated_bytes(factory: Callable[[], object], n: int = 10_000) -> int:
    """Measure what `n` objects cost with tracemalloc (includes per-instance __dict__)."""
    tracemalloc.start()
    try:
        before = tracemalloc.take_snapshot()
        keep = [factory() for _ in range(n)]
        after = tracemalloc.take_snapshot()
        total = sum(s.size_diff for s in after.compare_to(before, "filename"))
        del keep
        return total
    finally:
        tracemalloc.stop()


def opnames(func: Callable) -> list[str]:
    return [ins.opname for ins in dis.get_instructions(func)]


def profile_top(func: Callable[[], object], n: int = 5) -> str:
    profiler = cProfile.Profile()
    profiler.runcall(func)
    out = io.StringIO()
    pstats.Stats(profiler, stream=out).sort_stats("cumulative").print_stats(n)
    return out.getvalue()


# --- the same job written slow and fast ------------------------------------
def concat_slow(parts: list[str]) -> str:
    s = ""
    for p in parts:
        s += p      # may copy every time (CPython sometimes optimises in place; don't rely on it)
    return s


def concat_fast(parts: list[str]) -> str:
    return "".join(parts)


def dedupe_slow(items: list[int]) -> list[int]:
    seen: list[int] = []
    for x in items:
        if x not in seen:    # O(n) list scan -> O(n^2) overall
            seen.append(x)
    return seen


def dedupe_fast(items: list[int]) -> list[int]:
    return list(dict.fromkeys(items))   # O(n), keeps first-seen order
