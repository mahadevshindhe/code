# Level 10 – Modern Python, the standard library and idioms

Topics 95–104. Lab: [`lab10_pattern_matching.py`](../labs/pylabs/lab10_pattern_matching.py), a tokenizer, a recursive-descent parser, an evaluator and an algebraic simplifier.

---

## 95. Structural pattern matching (3.10)

`match` checks the **shape** of data and binds parts of it in one step:

```python
match node:
    case Num(value):                       # class pattern (positional via __match_args__)
        return value
    case BinOp("/", _, right) if evaluate(right) == 0:   # literal, wildcard, guard
        raise ZeroDivisionError
    case BinOp(op, left, right):
        return OPS[op](evaluate(left), evaluate(right))
    case _:
        raise TypeError(node)
```

| Pattern | Example |
|---|---|
| literal / value | `case 404:`, `case Status.PAID:` (a **dotted** name compares) |
| capture | `case x:` (a **bare** name always matches and binds) |
| sequence | `case ["go", direction]:`, `case [first, *rest]:` (not `str`/`bytes`) |
| mapping | `case {"type": "order", "id": oid, **rest}:` (extra keys allowed) |
| class | `case Point(x=0, y=y):`, `case str(s):` |
| OR / AS | `case "quit" \| "exit":`, `case ("north" \| "south") as d:` |
| guard | `case [x, y] if x == y:` |

---

## 96. Pattern-matching pitfalls and design

- **`case RED:` captures, it doesn't compare.** It matches everything and rebinds `RED` (the lab test proves this). Use `Colour.RED` or a literal.
- Order matters: the first match wins, so put the specific cases before the general ones.
- Dataclasses get `__match_args__` automatically. For other classes, define it yourself.
- `match` shines for tree-shaped data (ASTs, JSON events, protocol messages, command lines). For dispatch on one key, a `dict` of handlers is simpler, and for dispatch on behaviour, polymorphism is.
- Type checkers verify exhaustiveness over enums, `Literal`s and unions when you end with `case _: assert_never(x)`.

The lab's `simplify` shows the strength: rules like `BinOp("+", x, Num(0)) | BinOp("+", Num(0), x)` read like the algebra they implement.

---

## 97. Modern syntax you should use

```python
if (n := len(items)) > 10: ...                    # walrus (3.8): bind inside an expression
while chunk := f.read(8192): ...
f"{user!r} {price:,.2f} {x=}"                     # f-strings; = for debugging (3.8)
f"{'\n'.join(lines)}"                             # 3.12 (PEP 701): any quotes and backslashes inside
d1 | d2, d |= other                               # dict merge (3.9)
str.removeprefix("v"), removesuffix(".py")        # 3.9
zip(a, b, strict=True)                            # 3.10: length mismatch raises
except* ...; ExceptionGroup                       # 3.11
type Point = tuple[float, float]; class Box[T]:   # 3.12
t"Hello {name}"                                   # 3.14 template strings (PEP 750): a Template, not a str
```

Template strings let libraries process the interpolated values separately, for safe SQL, HTML escaping and structured logging. Use `pyupgrade` (built into ruff as `UP`) to modernise old code automatically.

---

## 98. Text, bytes and Unicode

- `str` is a sequence of Unicode code points. `bytes` is raw octets. Decode at the input boundary and encode at the output boundary: the "Unicode sandwich".
- **Always pass `encoding="utf-8"` to `open()`.** The default depends on the platform (cp1252 on Windows). UTF-8 mode (`-X utf8`, PEP 540) fixes that process-wide, and PEP 686 plans to make it the default in 3.15.
- Normalise before comparing user text: `unicodedata.normalize("NFC", s)`, and use `casefold()` rather than `lower()` for case-insensitive matching (`"ß".casefold() == "ss"`).
- `len("👍🏽")` is 2 (two code points). User-perceived characters (grapheme clusters) need a library.
- The lab's `slugify("Ünïcode")` gives `"n-code"`: ASCII-only regexes mangle real-world text. Transliterate, or allow `\w` with `re.UNICODE`.

---

## 99. Dates, times and time zones

```python
from datetime import datetime, timezone
from zoneinfo import ZoneInfo                    # 3.9: IANA database, replaces pytz
now = datetime.now(timezone.utc)                 # aware UTC
local = now.astimezone(ZoneInfo("Asia/Kolkata"))
```

- Store and compute in **aware UTC**, and convert to local time only for display.
- `datetime.utcnow()` returns a *naive* datetime and is deprecated since 3.12.
- Comparing naive and aware datetimes raises `TypeError`. Arithmetic across DST transitions needs care (wall-clock time vs elapsed time).
- Use `time.monotonic()`/`perf_counter()` for measuring durations, never the wall clock. Inject a clock in code you need to test (lab09's `FakeClock`).

---

## 100. Files, paths and serialization

```python
from pathlib import Path
cfg = Path.home() / ".app" / "config.toml"
data = tomllib.loads(cfg.read_text(encoding="utf-8"))        # 3.11: read-only TOML
for p in Path("logs").glob("**/*.log"): ...
```

| Format | Module | Notes |
|---|---|---|
| JSON | `json` | `default=` hook for custom types (lab02's `singledispatch` serialiser); orjson/msgspec for speed |
| TOML | `tomllib` | config files; no writer in the stdlib |
| CSV | `csv` | open with `newline=""` |
| pickle | `pickle` | Python-only, **never load untrusted data** (arbitrary code execution) |
| SQLite | `sqlite3` | an embedded DB; great for tools and tests |

Atomic file writes: write to a temp file in the same directory, `flush()` + `os.fsync()`, then `os.replace(tmp, target)`.

---

## 101. Logging done right

```python
log = logging.getLogger(__name__)                 # in every module
log.info("charged %s for order %s", amount, oid)  # lazy %-formatting: no cost if the level is disabled
log.exception("payment failed")                   # inside except: adds the traceback
```

- **Libraries** never configure logging (no `basicConfig`, no handlers). At most they add a `NullHandler`.
- **Applications** configure it once at the entry point (`logging.config.dictConfig`), preferably as JSON to stdout in containers.
- Add context (request ID, tenant) with a `logging.Filter` that reads `contextvars` (topic 73).
- Never log secrets or full payloads containing personal data.

---

## 102. Security pitfalls in Python

| Danger | Safe alternative |
|---|---|
| `eval`/`exec` on input | `ast.literal_eval` for literals; a real parser (the lab's interpreter evaluates arithmetic without `eval`) |
| `pickle`, `shelve`, `yaml.load` on untrusted data | JSON; `yaml.safe_load`; signed payloads |
| `subprocess.run(cmd, shell=True)` with input | an argument list: `subprocess.run(["git", "log", ref])` |
| SQL built with f-strings | parameterised queries (`cursor.execute(sql, params)`) |
| `random` for tokens | `secrets.token_urlsafe()`, `secrets.compare_digest` |
| `tarfile.extractall` on untrusted archives | `filter="data"` (3.12+, the default in 3.14) |
| `assert` for authorization | explicit checks (asserts vanish under `-O`) |
| `requests` without timeouts | always set `timeout=`: the default waits forever |

---

## 103. Idioms and anti-patterns

| Instead of | Write |
|---|---|
| `for i in range(len(xs)): xs[i]` | `for x in xs` / `for i, x in enumerate(xs)` |
| manual index pairing | `zip(a, b, strict=True)` |
| `if key in d: v = d[key] else: v = default` | `d.get(key, default)` |
| building a dict of lists by hand | `defaultdict(list)` / `itertools.groupby` (sorted) |
| `type(x) == Foo` | `isinstance(x, Foo)` (or a Protocol) |
| `except Exception: pass` | catch specific errors; log and re-raise |
| mutable default arguments | a `None` sentinel |
| getters and setters | plain attributes, then `@property` when needed |
| `global` state for config | pass a config object; `functools.cache` a loader |
| `open()` without `with` | `with open(..., encoding="utf-8") as f:` |
| string concatenation in loops | `"".join(parts)` |
| `os.path` gymnastics | `pathlib.Path` |
| printing for diagnostics | `logging` |
| `== None` / `== True` | `is None` / plain truthiness |

The Zen of Python (`import this`) in practice: **explicit** dependencies, **flat** modules, **simple** data (dicts, dataclasses) over deep class hierarchies, and errors that never pass silently.

---

## 104. Version feature map, and interview questions

| Version | Highlights |
|---|---|
| 3.8 | walrus `:=`, positional-only `/`, `f"{x=}"`, `functools.cached_property`, `typing.Protocol`/`Final`/`Literal`/`TypedDict` |
| 3.9 | `dict \|`, built-in generics `list[int]`, `zoneinfo`, `str.removeprefix`, PEG parser |
| 3.10 | `match`, `X \| Y` unions, `ParamSpec`, `zip(strict=)`, better error messages, `dataclass(slots=, kw_only=)` |
| 3.11 | ~25% faster, `ExceptionGroup`/`except*`, `TaskGroup`, `asyncio.timeout`, `tomllib`, `Self`, `StrEnum`, `add_note` |
| 3.12 | PEP 695 generics and `type`, PEP 701 f-strings, `itertools.batched`, immortal objects, `utcnow` deprecated |
| 3.13 | experimental free-threading and JIT, new REPL, `TypeIs`, `ReadOnly`, `@deprecated`, `copy.replace` |
| 3.14 | lazy annotations (PEP 649), t-strings (PEP 750), supported free-threading, `concurrent.interpreters`, `except A, B` without parentheses, `compression.zstd`, incremental GC |

**Interview questions (advanced):**

1. Walk through what happens on `obj.attr`: data descriptors, the instance dict, non-data descriptors, `__getattr__`.
2. Why is `__hash__` set to `None` when you define `__eq__`? Design a hashable value object.
3. Explain the GIL. When do threads help, and why can a "thread-safe because of the GIL" counter still lose updates?
4. `asyncio.gather` vs `TaskGroup`: failure and cancellation semantics.
5. How does `super()` work with multiple inheritance? Give the MRO of a diamond.
6. Write a decorator with arguments that preserves the signature for type checkers.
7. Generators vs lists: memory, laziness, single pass, and cleanup of half-consumed generators.
8. How would you find a memory leak in a long-running Python service?
9. How do imports work, and what causes "partially initialized module" errors?
10. When do you choose a Protocol, an ABC, or a plain duck-typed function?
11. How do you make a CPU-bound Python service use all cores? Discuss processes, native code, and free-threading.
12. Why is `pickle.loads` on request data a security hole?
