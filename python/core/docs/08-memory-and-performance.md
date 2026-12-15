# Level 8 – Memory, internals and performance

Topics 75–84. Lab: [`lab08_performance.py`](../labs/pylabs/lab08_performance.py).

---

## 75. How CPython runs your code

Source → tokens → AST → **bytecode** (`__pycache__/*.pyc`) → the evaluation loop in `ceval.c`.

```python
import dis
dis.dis(func)          # LOAD_FAST (local), LOAD_GLOBAL (dict lookup), BINARY_OP, CALL ...
```

- **3.11:** the specializing adaptive interpreter (PEP 659) rewrites hot instructions for the types it actually sees (for example `LOAD_ATTR_INSTANCE_VALUE`). This made 3.11 about 25% faster than 3.10.
- **3.13+:** an experimental copy-and-patch JIT (PEP 744), off by default.
- Compile-time **constant folding**: `24 * 60 * 60` is stored as `86400` (lab test).
- Locals are array slots (`LOAD_FAST`), while globals and builtins are dict lookups. That's why hot loops sometimes bind globals to locals (`len=len`). Measure before you do it.

---

## 76. Memory management: refcounts and the cycle GC

- Every object has a **reference count**. It's freed the instant the count reaches 0, deterministically.
- **Reference cycles** (`a.other = b; b.other = a`) never reach 0. The **cyclic garbage collector** finds them periodically. It's generational in ≤3.13 and incremental in 3.14.
- `gc.collect()` forces a collection. `gc.freeze()` before forking keeps pre-fork objects out of collections, which preserves copy-on-write pages in prefork servers.
- **Immortal objects** (3.12, PEP 683): `None`, small ints and interned strings have fixed refcounts, which helps multi-core scaling.
- Memory allocator: `pymalloc` serves objects up to 512 bytes from arenas. Freed memory goes back to Python's pools, not always to the OS, so RSS can stay high after a spike.

The lab proves both paths: `del` on a weakly-parented tree frees it immediately, while a two-object cycle survives until `gc.collect()`.

---

## 77. Weak references

```python
cache = weakref.WeakValueDictionary()   # entries disappear when the object dies elsewhere
parent_ref = weakref.ref(parent)        # back-pointers without cycles
weakref.finalize(obj, callback)         # reliable cleanup hook (unlike __del__)
```

Use them for caches that mustn't keep objects alive, observer lists, and parent links in trees. Not every object can be weakly referenced: `int`, `str` and `tuple` can't, and `__slots__` classes need `"__weakref__"` in their slots.

Avoid `__del__`: its timing is unpredictable, exceptions in it are ignored, and it complicates GC. Prefer context managers or `finalize`.

---

## 78. Object size

| | Approx. bytes (64-bit, 3.12) |
|---|---|
| `int` (small) | 28 |
| `float` | 24 |
| empty `str` / per ASCII char | 49 / +1 (PEP 393: 1, 2 or 4 bytes/char depending on the widest char) |
| empty `list` / per slot | 56 / +8 (pointer) |
| empty `dict` | 64; grows in steps |
| instance with `__dict__` vs `__slots__` | lab: 10,000 two-attribute objects took **889 KB vs 566 KB** |

- `sys.getsizeof` is **shallow**: it doesn't count referenced objects (lab test). Use `tracemalloc` or `pympler` for real totals.
- Large homogeneous numeric data: `array.array`, `bytes`/`bytearray`, `memoryview` (zero-copy slicing) or NumPy store raw values, not pointers to boxed objects (8 bytes per float vs 32+).

---

## 79. Measure first

| Tool | Question it answers |
|---|---|
| `timeit` / `python -m timeit` | is A faster than B (microbenchmark)? Use `min` of several repeats |
| `cProfile` + `pstats`, snakeviz | which functions take the time (deterministic, high overhead) |
| `py-spy` / `scalene` | where a *running production* process spends time (sampling, low overhead) |
| `tracemalloc` | which lines allocate memory; diff snapshots to find leaks |
| `memray` | full allocation profiles, native frames included |
| `perf` + `-X perf` (3.12) | Python frames in Linux `perf` |

The lab's `profile_top` wraps `cProfile` for a quick look at the hottest functions.

---

## 80. Complexity of the built-ins

| Operation | Cost |
|---|---|
| `list.append`, `pop()`, index | O(1) amortised |
| `list.insert(0, x)`, `pop(0)`, `x in list` | **O(n)**: use `deque` or a `set` |
| `dict`/`set` get, set, `in` | O(1) average |
| `sorted`/`list.sort` | O(n log n), Timsort/Powersort: very fast on partly sorted data |
| `heapq.heappush`/`pop` | O(log n) |
| `bisect` | O(log n) search, O(n) insert |
| `str` concatenation in a loop | potentially O(n²): use `"".join` |

The lab's measured result: removing duplicates from 4,000 ints took **148 ms** with a list scan and **0.38 ms** with `dict.fromkeys`, about 400× faster. The algorithm beats any micro-optimisation.

---

## 81. Fast idioms

- Built-ins and comprehensions over manual loops: `sum`, `any`, `all`, `min(key=)`, `"".join`, `collections.Counter`.
- A `set` for membership tests, and `dict.get`/`setdefault`/`defaultdict` instead of check-then-insert.
- Generators to avoid materialising large intermediate lists.
- `str.startswith(tuple)`, `str.translate`, and precompiled `re` patterns in loops.
- Avoid attribute chains in hot loops (`self.a.b.c`): hoist them into a local.
- Use `__slots__` or `dataclass(slots=True)` for millions of small objects.
- `functools.cache` for pure, repeated computations (bound the size in long-running processes).

---

## 82. Caching strategies

| Scope | Tool |
|---|---|
| a pure function in one process | `functools.cache` / `lru_cache(maxsize=…)` |
| a per-instance computed value | `functools.cached_property` |
| bounded, with custom eviction | `OrderedDict` LRU (lab), `cachetools` (TTL/LFU) |
| shared across processes or hosts | Redis or Memcached; plan for stampedes and invalidation (see [system design: caching](../../../system-design)) |

Caches need a **size bound**, a **freshness policy** and **metrics** (hit rate). The lab's `LRUCache` exposes `hits` and `misses`.

---

## 83. Going native

When profiling shows a CPU hotspot that can't be fixed with algorithms:

1. **Vectorise**: NumPy, pandas or Polars (Polars is Rust-based and multi-threaded).
2. **Compile Python-like code**: Cython, mypyc (compiles type-annotated modules; mypy itself is built with it), or Numba (`@njit` for numeric loops).
3. **Write an extension**: Rust with PyO3/maturin (the modern default: memory-safe, and how ruff, Pydantic v2 and Polars are built), C/C++ via the C API, pybind11 or nanobind, or `ctypes`/`cffi` for existing shared libraries.
4. **Use a different runtime**: PyPy, a tracing JIT that's often 4–10× faster on pure-Python loops, with weaker C-extension compatibility.

Native code that releases the GIL also makes threads useful for CPU work.

---

## 84. Performance by Python version

| Version | Performance-relevant changes |
|---|---|
| 3.11 | specializing interpreter (~25% faster), zero-cost `try`, cheaper frames |
| 3.12 | comprehension inlining (PEP 709), immortal objects, per-interpreter GIL (C API), `-X perf` |
| 3.13 | experimental JIT, experimental free-threaded build, `locals()` semantics fixed (PEP 667) |
| 3.14 | free-threaded build supported, incremental GC, tail-calling interpreter on some compilers, stdlib subinterpreters |

Upgrading the interpreter is often the cheapest speed-up you'll get. Benchmark your own workload with `pyperformance` or your test suite.

---

### Check yourself

1. Why can a process's RSS stay high after a big list is freed?
2. Two objects reference each other and nothing else references them. When are they freed?
3. Your service holds 50 million small records. List three ways to cut memory.
4. `cProfile` says 80% of the time is spent in `list.__contains__`. What's the fix?
