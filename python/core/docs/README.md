# Advanced Python — Documentation

A complete Python track for experienced developers: the data model, functions, iteration, OOP and metaprogramming, error handling, typing, concurrency, internals and performance, packaging and testing, and modern idioms.
Target version: **Python 3.12+**, with notes for 3.13 and 3.14 where behaviour differs. Hands-on coding labs with pytest suites are in [`../labs/`](../labs/README.md).

## How each topic is written

Every topic follows the same shape where it applies:

- **Concept**: what it is and how it works under the hood.
- **Example**: runnable Python (most examples come from, or are tested in, the labs).
- **Senior view**: trade-offs, and when to use it in real systems.
- **Pitfalls**: what breaks in production or in interviews.

Each level ends with "Check yourself" questions.

## Levels

| Level | File | Topics | Lab |
|-------|------|--------|-----|
| 1 – The data model | [01-data-model.md](01-data-model.md) | 1–10 | lab01 |
| 2 – Functions, closures, decorators | [02-functions-and-decorators.md](02-functions-and-decorators.md) | 11–20 | lab02 |
| 3 – Iterators and generators | [03-iterators-and-generators.md](03-iterators-and-generators.md) | 21–30 | lab03 |
| 4 – Classes, descriptors, metaprogramming | [04-oop-and-metaprogramming.md](04-oop-and-metaprogramming.md) | 31–42 | lab04 |
| 5 – Exceptions and context managers | [05-exceptions-and-context-managers.md](05-exceptions-and-context-managers.md) | 43–52 | lab05 |
| 6 – Type hints | [06-type-hints.md](06-type-hints.md) | 53–62 | lab06 |
| 7 – Concurrency (threads, processes, asyncio) | [07-concurrency.md](07-concurrency.md) | 63–74 | lab07 |
| 8 – Memory, internals, performance | [08-memory-and-performance.md](08-memory-and-performance.md) | 75–84 | lab08 |
| 9 – Modules, packaging, testing | [09-modules-packaging-testing.md](09-modules-packaging-testing.md) | 85–94 | lab09 |
| 10 – Modern Python and idioms | [10-modern-python-and-idioms.md](10-modern-python-and-idioms.md) | 95–104 | lab10 |

## Topic index

**1 Data model:** 1 objects: identity, type, value · 2 names and references · 3 mutability, hashability · 4 `==` vs `is`, interning · 5 special-method dispatch · 6 `repr`/`str`/`format` · 7 container protocols, `collections.abc` · 8 numeric protocol, `NotImplemented`, `Decimal` · 9 `__eq__`/`__hash__`, `__slots__` · 10 truthiness, copy, pickle, `__reduce__`

**2 Functions:** 11 functions as objects · 12 parameter kinds `/` `*`, unpacking · 13 default-argument trap · 14 LEGB, `global`/`nonlocal` · 15 closures, late binding · 16 decorators, `wraps` · 17 decorator factories, class decorators, decorating methods · 18 `functools` · 19 higher-order functions, `operator` · 20 `inspect`, callables

**3 Iteration:** 21 iterable vs iterator · 22 how `for` works, `iter(callable, sentinel)` · 23 generators · 24 comprehensions · 25 `yield from` · 26 `send`/`throw`/`close` · 27 `itertools` · 28 lazy pipelines · 29 cleanup, PEP 479 · 30 `collections`, `heapq`, `bisect`

**4 OOP:** 31 attribute lookup · 32 class vs instance attributes · 33 properties · 34 descriptors · 35 instance/class/static methods · 36 MRO, `super()` · 37 cooperative multiple inheritance, mixins · 38 ABCs · 39 Protocols · 40 dataclasses vs NamedTuple/attrs/Pydantic · 41 enums · 42 `__init_subclass__`, metaclasses

**5 Errors & resources:** 43 hierarchy · 44 `try`/`else`/`finally` · 45 chaining · 46 custom exceptions · 47 `ExceptionGroup`, `except*` · 48 notes, logging exceptions · 49 context managers · 50 `contextlib` · 51 `ExitStack`, async CMs · 52 EAFP, `assert`, warnings

**6 Typing:** 53 gradual typing · 54 basics, `collections.abc` · 55 `None`, narrowing · 56 PEP 695 generics · 57 Protocols · 58 `TypedDict`, `Literal`, `NewType` · 59 `ParamSpec` · 60 `overload`, `Self`, `TypeIs` · 61 mypy/pyright adoption · 62 runtime annotations, PEP 563/649

**7 Concurrency:** 63 models · 64 GIL, free-threading · 65 threading primitives · 66 `concurrent.futures` · 67 multiprocessing · 68 asyncio basics · 69 `TaskGroup`, cancellation · 70 limits, queues, hedging · 71 sync/async bridging · 72 async iterators · 73 `contextvars` · 74 choosing, bug catalogue

**8 Performance:** 75 bytecode, specializing interpreter, JIT · 76 refcount, GC · 77 weakrefs · 78 object size, `__slots__` · 79 profiling tools · 80 complexity · 81 fast idioms · 82 caching · 83 native acceleration · 84 performance by version

**9 Modules & testing:** 85 import system · 86 packages · 87 import side effects, cycles · 88 dynamic imports, plugins · 89 `pyproject.toml` · 90 venvs, uv, lockfiles · 91 pytest · 92 mocking · 93 property-based tests, coverage · 94 toolchain

**10 Modern Python:** 95 pattern matching · 96 matching pitfalls · 97 modern syntax, t-strings · 98 text and Unicode · 99 datetimes, time zones · 100 pathlib, serialization · 101 logging · 102 security pitfalls · 103 idioms and anti-patterns · 104 version map, interview questions

## Suggested path

- **Experienced developer new to "deep" Python:** Levels 1–5 with Labs 01–05, then Level 10.
- **Senior/lead engineer:** Levels 4, 6, 7 and 9 first (design, typing, concurrency, project structure), then Level 8 for production performance work, Labs 04, 06, 07, 09.
- **Interview prep:** the "Check yourself" section of each level, then topic 104.
