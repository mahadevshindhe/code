# Level 2 – Functions, scopes, closures and decorators

Topics 11–20. Lab: [`lab02_functions.py`](../labs/pylabs/lab02_functions.py).

---

## 11. Functions are objects

`def` is an executable statement. It builds a function object, from a compiled **code object** (`f.__code__`) plus defaults, closure cells and globals, and binds it to a name.

```python
f.__name__, f.__qualname__, f.__defaults__, f.__kwdefaults__, f.__closure__, f.__annotations__
f.__code__.co_varnames, f.__code__.co_consts
```

Because `def` runs at import time, a module's top level is code that executes. Keep it free of side effects (topic 87).

---

## 12. Parameter kinds and unpacking

```python
def api(pos_only, /, normal, *args, kw_only, **kwargs): ...
def clamp(value, /, *, lo, hi): ...     # lab02
```

| Marker | Effect | Why |
|---|---|---|
| `/` (3.8) | everything before it is positional-only | you can rename the parameter freely; mirrors C builtins (`len(obj)`) |
| `*` or `*args` | everything after it is keyword-only | forces call sites to say what they mean: `clamp(x, lo=0, hi=1)` |

Unpacking at call sites: `f(*seq, **mapping)`. In assignments: `first, *rest = items`, `a, (b, c) = 1, (2, 3)`. Merging: `{**defaults, **overrides}`, `[*a, *b]`, `d1 | d2` (3.9).

**Senior view.** Keyword-only parameters are the cheapest API-evolution tool you have. Add new options as keyword-only with defaults, and no caller breaks.

---

## 13. Default values are evaluated once

```python
def append_bad(item, bucket=[]):    # the list is created when `def` runs, then shared
def append_good(item, bucket=None):
    if bucket is None:
        bucket = []
```

The shared default lives on the function: `append_bad.__defaults__[0]`. The same trap hits `datetime.now()` used as a default: it records the import time, not the call time.

---

## 14. Scopes: LEGB, `global`, `nonlocal`

Name lookup order: **L**ocal → **E**nclosing functions → **G**lobal (module) → **B**uiltins.

Scope is decided **at compile time**: any assignment to a name inside a function makes it local for the *whole* function body.

```python
count = 0
def bump():
    count += 1      # UnboundLocalError: count is local (it's assigned), read before assignment
```

- `global name` rebinds a module-level name. It's almost always a design smell; prefer an object or a return value.
- `nonlocal name` rebinds a name in the enclosing function: needed for closures that keep state.
- Comprehensions have their own scope (their loop variable doesn't leak). 3.12 inlines them (PEP 709) for speed without changing visible scoping.
- Classes don't create an enclosing scope for methods: inside a method, refer to class attributes as `self.x` or `cls.x`.

---

## 15. Closures and late binding

A closure is a function that keeps references to variables of its enclosing scope in **cells** (`f.__closure__`).

```python
def make_counter():
    count = 0
    def inc():
        nonlocal count
        count += 1
        return count
    return inc
```

**Late binding:** closures capture *variables*, not values.

```python
[lambda x: x * i for i in range(3)]        # all multiply by 2
[lambda x, i=i: x * i for i in range(3)]   # default captures each value; or functools.partial
```

**Senior view.** Closures are lightweight objects. If you need more than one or two pieces of state, or you want introspection, write a class with `__call__`.

---

## 16. Decorators

`@deco` above `def f` is exactly `f = deco(f)`, applied bottom-up. It runs once, at definition time.

```python
def call_counter(func):
    @functools.wraps(func)            # copy __name__, __doc__, __qualname__, __wrapped__, __dict__
    def wrapper(*args, **kwargs):
        wrapper.calls += 1
        return func(*args, **kwargs)
    wrapper.calls = 0
    return wrapper
```

Always use `functools.wraps`. Without it, logs, tracebacks, `help()`, pytest fixtures and FastAPI's dependency resolution all see `wrapper`. `inspect.signature` follows `__wrapped__` to report the real signature.

Common uses: logging, timing, retries, auth checks, caching, registration (`@app.route`), validation, transactions.

---

## 17. Decorator factories, class decorators, decorating methods

A decorator that takes arguments is a function that **returns** a decorator: three levels deep.

```python
@retry(attempts=4, exceptions=(ConnectionError,), delay=0.1)
def call_api(): ...
# == call_api = retry(attempts=4, ...)(call_api)
```

In the lab's `retry`, the configuration is validated when the decorator is applied (fail fast at import), and `sleep` is injected, so tests run instantly and can assert on the backoff sequence.

- **Class-based decorators** (`class memoize: __init__(func); __call__(*args)`) keep state cleanly. However, a class instance isn't a descriptor, so as written it **loses `self` on methods**. Fix: implement `__get__` to return `functools.partial(self, instance)` (lab02).
- **Class decorators** receive a class and return it (possibly modified): `@dataclass`, `@total_ordering`, registration.
- **Typed decorators** use `ParamSpec` so type checkers keep the signature (topic 59).

---

## 18. `functools` essentials

| Tool | Use |
|---|---|
| `cache` / `lru_cache(maxsize=…)` | memoise pure functions; `.cache_info()`, `.cache_clear()`; args must be hashable |
| `cached_property` | compute once per instance, store in `__dict__` (needs `__dict__`, not thread-locked since 3.12) |
| `partial` | pre-fill arguments; picklable, unlike lambdas |
| `reduce` | fold; usually `sum`/`max`/a loop is clearer |
| `singledispatch` / `singledispatchmethod` | overload on the first argument's type; union types in `register` (3.11) |
| `total_ordering` | derive `<=`, `>`, `>=` from `__eq__` and `__lt__` |
| `wraps` / `update_wrapper` | decorator metadata |

**Pitfalls.** `lru_cache` on a method caches `self` too: instances are kept alive by the cache (a memory leak), and the cache is shared by all instances. Cache at module level keyed by an ID, or use `cached_property`. Caching a function that returns a mutable object hands every caller the *same* object.

---

## 19. Higher-order functions, lambdas, `operator`

- `map`/`filter` return lazy iterators. A comprehension is usually clearer.
- `sorted(items, key=operator.attrgetter("price"))`, `itemgetter(0, 2)`, `methodcaller("strip")` are faster and picklable, unlike lambdas.
- `lambda` is limited to a single expression with no statements. Name the function if it's longer than a short `key=`.
- `min`/`max`/`sorted` accept `key=`, and `min`/`max` also accept `default=`. `sorted` is stable, so sort by a secondary key first, then the primary one.

```python
compose(f, g, h)(x) == f(g(h(x)))      # lab02: functools.reduce over functions
```

---

## 20. Introspection and callables

```python
inspect.signature(f).parameters["lo"].kind     # KEYWORD_ONLY
inspect.signature(f).bind(*args, **kwargs)     # validate a call without making it
callable(obj)                                  # functions, classes, objects with __call__
inspect.getsource(f), inspect.iscoroutinefunction(f)
```

Frameworks such as pytest fixtures, FastAPI dependencies, Typer and Click CLIs, and dependency-injection containers are built on `inspect.signature` plus type hints.

---

### Check yourself

1. Why does `count += 1` in a nested function raise `UnboundLocalError` when `print(count)` works?
2. Write a `timeout(seconds)` decorator factory. What happens to `__name__` without `wraps`?
3. Why can an `lru_cache`d method leak memory?
4. When is a class with `__call__` better than a closure?
