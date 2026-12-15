# Level 5 – Exceptions and resource management

Topics 43–52. Lab: [`lab05_context_errors.py`](../labs/pylabs/lab05_context_errors.py).

---

## 43. The exception hierarchy

```
BaseException
 ├── BaseExceptionGroup
 ├── GeneratorExit, KeyboardInterrupt, SystemExit      <- not Exception: control flow, not errors
 ├── asyncio.CancelledError                            <- BaseException since 3.8, for the same reason
 └── Exception
      ├── ExceptionGroup, ArithmeticError, LookupError (KeyError, IndexError)
      ├── OSError (FileNotFoundError, ConnectionError, TimeoutError, PermissionError …)
      └── ValueError, TypeError, AttributeError, RuntimeError (RecursionError, NotImplementedError)
```

Catch `Exception`, never bare `except:` and rarely `BaseException`. Otherwise you swallow Ctrl-C, `sys.exit()`, and asyncio cancellation (topic 69).

---

## 44. `try` / `except` / `else` / `finally`

```python
try:
    q = a / b                     # only the code that can raise what you catch
except ZeroDivisionError:
    ...
else:
    use(q)                        # runs only if no exception: keeps the try block narrow
finally:
    cleanup()                     # always: success, exception, return, break
```

- Order `except` clauses from specific to general. Catch several types with `except (A, B) as e:`. The parentheses become optional in 3.14 when there's no `as` (PEP 758).
- `e` is **deleted** at the end of the `except` block, to break the traceback → frame → `e` reference cycle. Assign it elsewhere if you need it later (the lab tests this).
- A `return` inside `finally` swallows the in-flight exception. 3.14 emits a `SyntaxWarning` for `return`/`break`/`continue` in `finally` (PEP 765).

---

## 45. Raising and chaining

```python
raise ConfigError(f"invalid port {raw!r}") from e    # explicit cause: "direct cause of"
raise NotFound("user", uid) from None                 # hide an irrelevant inner error
raise                                                  # re-raise the current exception unchanged
```

Raising inside an `except` block without `from` sets `__context__` implicitly ("During handling of the above exception, another exception occurred"). Translate errors at **layer boundaries** (the HTTP client's `ValueError` becomes the domain's `ConfigError`), and keep the cause.

---

## 46. Designing custom exceptions

```python
class AppError(Exception): ...                 # one root per library/app
class NotFound(AppError):
    def __init__(self, kind, key):
        super().__init__(f"{kind} {key!r} not found")
        self.kind, self.key = kind, key        # structured data for handlers, not just a string
```

Guidelines:

- One root class lets callers write `except mylib.Error`.
- Name exceptions after **what went wrong** (`PaymentDeclined`), not where (`PaymentServiceError`).
- Carry machine-readable fields such as an error code, the HTTP status, or `retryable`.
- Don't use exceptions for expected, frequent outcomes in hot loops. Return a value, or `None`.

---

## 47. Exception groups and `except*` (3.11)

When **several** independent failures happen together (concurrent tasks, validating every field), raise them all at once:

```python
raise ExceptionGroup("invalid sign-up", [ValidationError(...), ValidationError(...)])

try:
    validate(form)
except* ValidationError as group:      # matches the subgroup of ValidationErrors
    errors = {e.field: str(e) for e in group.exceptions}
except* TypeError as group:            # another clause can run for the same raise
    ...
```

- Unmatched exceptions are re-raised in a new group.
- `asyncio.TaskGroup` raises `ExceptionGroup`s (topic 69). Code that awaits task groups needs `except*`.
- **Lab finding:** `return`, `break` and `continue` are a `SyntaxError` inside `except*`. Assign to a variable, and return after the block.
- pytest: `excinfo.group_contains(ValidationError)`.

---

## 48. Notes, tracebacks and logging exceptions

```python
err.add_note("hint: use at least 8 characters")     # 3.11: printed under the traceback
log.exception("payment failed for %s", order_id)     # logs ERROR + traceback; call inside except
traceback.format_exception(exc)                       # 3.10 single-arg form
```

Log an exception **once**, at the boundary that handles it (request handler, job runner). Logging at every layer *and* re-raising produces the same stack trace five times.

---

## 49. Context managers

`with cm as x:` calls `x = cm.__enter__()`, then `cm.__exit__(exc_type, exc, tb)` no matter how the block exits. If `__exit__` returns a truthy value, the exception is **swallowed**. Return `None` or `False` unless swallowing is the whole point (`suppress`).

```python
class Transaction:
    def __enter__(self): self.begin(); return self
    def __exit__(self, exc_type, exc, tb):
        self.rollback() if exc_type else self.commit()     # returns None: error propagates
```

Use one for every acquire/release pair: files, locks, DB transactions and connections, temp dirs, `os.chdir`, monkey-patching, spans and timers.

---

## 50. `contextlib`

| Tool | Use |
|---|---|
| `@contextmanager` | a generator-based context manager: code before `yield` is enter, after is exit. **Wrap the `yield` in try/finally**, or cleanup is skipped on error (lab: `temp_env`) |
| `suppress(FileNotFoundError)` | ignore specific errors, explicitly |
| `closing(obj)` | call `.close()` on exit |
| `nullcontext(value)` | a "maybe a context manager" placeholder |
| `redirect_stdout` | capture output from legacy code |
| `chdir(path)` (3.11) | temporary working directory (not thread-safe: process-global) |
| `ContextDecorator` | a context manager that also works as a decorator |

---

## 51. `ExitStack` and async context managers

```python
with ExitStack() as stack:
    files = [stack.enter_context(open(p)) for p in paths]   # dynamic number of resources
    stack.callback(cleanup_tmp)                             # arbitrary cleanup, LIFO
```

If the third `open` fails, the first two are still closed. The lab proves it with a fake opener.

Async versions: `async with`, `__aenter__`/`__aexit__`, `@asynccontextmanager`, `AsyncExitStack`. Use them for connection pools, sessions, and locks in asyncio code.

---

## 52. EAFP vs LBYL, assertions, warnings

- **EAFP** ("easier to ask forgiveness"): `try: d[k] except KeyError:`. **LBYL**: `if k in d:`. EAFP is idiomatic, and it avoids the race in LBYL file checks: `if os.path.exists(p): open(p)` can fail between the two calls.
- `assert` is for internal invariants only. It's **removed under `python -O`**, so never use it to validate input or enforce security.
- `warnings.warn(msg, DeprecationWarning, stacklevel=2)` points at the caller. Run tests with `-W error::DeprecationWarning` to catch API drift. 3.13 adds the `@warnings.deprecated` decorator (PEP 702), which type checkers understand.

---

### Check yourself

1. Why must the `yield` in a `@contextmanager` function sit inside `try/finally`?
2. When should you use `raise … from None`?
3. Your handler awaits a `TaskGroup`, and two tasks fail with different errors. What reaches the `except` clause?
4. Why is `except Exception` safer than bare `except` in asyncio code?
