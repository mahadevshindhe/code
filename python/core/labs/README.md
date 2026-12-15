# Advanced Python — Coding Labs

Hands-on labs for the 104 topics in [`../docs`](../docs/README.md). Each lab is a module of reference solutions in `pylabs/`, plus a pytest file in `tests/` that states what "correct" means. The tests are the exercises.

## Prerequisites

- Python **3.12+** (lab 06 uses PEP 695 generic syntax)
- `pytest` (8+). Optional: `mypy`, which enables the `mypy --strict` check on lab 06.

```bash
cd labs
python -m venv .venv && . .venv/bin/activate      # Windows: .venv\Scripts\activate
pip install -e ".[dev]"                            # or just: pip install pytest
pytest                                             # 203 tests (+1 mypy check if installed), ~4 s
pytest tests/test_lab07_concurrency.py -s          # one lab, showing printed measurements
pytest -k "TaskGroup or except_star"               # by name
```

## How to work through a lab

1. Read the docs level for the lab.
2. Read the lab's test file: each test is one requirement.
3. Empty out the function bodies in `pylabs/labNN_*.py` (replace them with `raise NotImplementedError`) and implement them again until the tests pass.
4. Compare with the reference (`git diff`; `git checkout` restores it), then do the "break it" experiments below. Seeing a test fail for the right reason is half the lesson.

## Labs

| Lab | Topics | Code (`pylabs/…`) | What the tests prove |
|---|---|---|---|
| 01 Data model | 1–10 | `lab01_data_model`: `Vector`, `Money`, `Deck` | protocols via dunders; slicing returns `Vector`; `NotImplemented` → reflected ops and `TypeError`; hash/eq contract; `__slots__` blocks attributes; immutable `Money` with `Decimal`; aliasing, `t[1] += [3]` trap, shallow vs deep copy; `__len__` + `__getitem__` give iteration, `in`, `reversed`, `random.choice` |
| 02 Functions | 11–20 | `lab02_functions`: `clamp`, `retry`, `memoize`, `to_jsonable` | `/` and `*` parameters; mutable default shared on `__defaults__`; closures and late binding; `retry` with injected sleep and exponential backoff; `wraps` keeps metadata; stacking order; class decorator that works on methods (`__get__`); `lru_cache` stats; `singledispatch` with unions and subclasses |
| 03 Iteration | 21–30 | `lab03_iterators`: `Countdown`, `chunked`, pipeline, `running_average` | iterable vs one-shot iterator; lazy validation; pipeline reads only 2 lines for the first result; generator ≪ list memory; `send`/`throw`/return value; `yield from` forwarding; `finally` on `close()` and GC; PEP 479; infinite prime generator |
| 04 OOP | 31–42 | `lab04_oop`: descriptors, `Service` MRO, `Plugin`, `SingletonMeta`, `Version` | validating descriptors with `__set_name__`; data descriptor beats instance dict; `cached_property` invalidation; cooperative `super()` across a diamond; inconsistent MRO rejected; `__init_subclass__` registry; metaclasses; ABC vs runtime Protocol; frozen/ordered/slots dataclass; `StrEnum`, `Flag` |
| 05 Errors & resources | 43–52 | `lab05_context_errors`: `Timer`, `temp_env`, `open_all`, `validate` | `__exit__` runs on error; env restored on exception; `ExitStack` closes earlier resources LIFO when a later open fails; `raise from` / `from None`; implicit context; `else`/`finally` order; `return` in `finally` swallows; `ExceptionGroup` + notes; `except*` splitting |
| 06 Typing | 53–62 | `lab06_typing`: `Stack[T]`, `max_by`, `Repository`, `logged` | PEP 695 type params exist at runtime; structural repository; `TypedDict` is a plain dict (validate at the boundary); hints aren't enforced; `overload`/`Literal`/`TypeGuard`; `ParamSpec` decorator; **module passes `mypy --strict`** |
| 07 Concurrency | 63–74 | `lab07_concurrency`: counters, `fetch_all`, process pool, asyncio helpers | unlocked counter loses ~60% of increments despite the GIL; thread pool overlaps I/O; process pool for CPU work; bounded queue worker; semaphore caps asyncio concurrency at exactly 3; `TaskGroup` failure cancels siblings; `asyncio.timeout`; hedged request cancels the loser; `to_thread` keeps the loop responsive |
| 08 Performance | 75–84 | `lab08_performance`: `LRUCache`, `ImageRegistry`, `Node` | LRU eviction; refcount changes; cycles need `gc.collect()`; weak-value cache doesn't keep objects alive; weak parent links free immediately; `__slots__` saves ~35% memory (measured with `tracemalloc`); `getsizeof` is shallow; `dis` shows `LOAD_GLOBAL`; constant folding; `cProfile`; O(n²) → O(n) dedupe is ~400× faster |
| 09 Modules & testing | 85–94 | `lab09_modules_testing`: `load_object`, `discover_plugins`, `WeatherService` | `module:attr` loading; module cache; plugin discovery from a package created in `tmp_path`; PEP 562 deprecation shim; `__all__`; fixtures composed from `conftest.py`; `Mock(spec=…)`; `side_effect`; parametrize with ids; `caplog`, `capsys`, `monkeypatch`; patch where it's looked up; stale-on-error cache with a fake clock |
| 10 Capstone: pattern matching | 95–104 | `lab10_pattern_matching`: tokenizer, parser, `evaluate`, `simplify`, `handle_event`, `run_command` | precedence and associativity; class, sequence, mapping, OR, AS patterns and guards; algebraic simplification preserves values; the `case RED:` capture trap |

## Break-it experiments

| Lab | Change | Expected |
|---|---|---|
| 01 | delete `Money.__reduce__` | `copy`/`deepcopy`/`pickle` test fails: they rebuild slotted objects with `setattr` |
| 01 | delete `__rmul__ = __mul__` | `2 * v` raises `TypeError` |
| 01 | delete `Vector.__hash__` | `TypeError: unhashable type` (defining `__eq__` set `__hash__ = None`) |
| 02 | remove `@functools.wraps` in `retry` | metadata test fails: `__name__ == "wrapper"` |
| 02 | delete `memoize.__get__` | method test fails: `self` is never passed |
| 03 | replace the generator `chunked` with one returning a list | the infinite-input test hangs |
| 04 | remove `super().__init__(**kwargs)` from `Loggable` | `Cacheable` is skipped: trace and `ttl` assertions fail |
| 05 | remove the `try/finally` around `yield` in `temp_env` | env vars leak after an exception |
| 07 | remove the `async with sem` in `gather_limited` | peak concurrency goes from 3 to 20 |
| 07 | replace `asyncio.to_thread` with a direct `func()` call | the ticker stalls: blocking code freezes the loop |
| 08 | use `dedupe_slow` in a hot path | that's the 400× gap printed by the test |
| 10 | move the `case BinOp(op, left, right)` before the `/` guard in `evaluate` | the division-by-zero test gets Python's error instead of ours |

## Findings from building these labs (Python 3.12.1, Windows)

- **An immutable class (`__setattr__` raises) broke `copy.copy`, `deepcopy` and `pickle`**, because they restore slotted state with `setattr`. `__reduce__` returning `(cls, args)` fixes all three.
- **`return` inside `except*` is a `SyntaxError`**: `'break', 'continue' and 'return' cannot appear in an except* block`. Collect results in a variable.
- **`from __future__ import annotations` on 3.12 broke `typing.get_type_hints()` for PEP 695 generic functions** (`NameError: name 'T' is not defined`) **and made `TypedDict.__required_keys__` count a `NotRequired` key as required.** Lab 06 doesn't use the future import.
- **The GIL didn't protect a read-modify-write counter**: 8 threads × 200 increments lost 1,013 of 1,600 updates when a preemption point sat between the read and the write.
- **`__slots__` cut memory for 10,000 two-field objects from 889 KB to 566 KB.**
- **Dedupe of 4,000 ints: 148 ms with a list scan vs 0.38 ms with `dict.fromkeys`.**
