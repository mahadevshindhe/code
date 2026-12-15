# Level 6 – Type hints and static typing

Topics 53–62. Lab: [`lab06_typing.py`](../labs/pylabs/lab06_typing.py) (passes `mypy --strict`).

---

## 53. What type hints are (and aren't)

- Hints are **metadata**. The interpreter doesn't enforce them: `add("a", "b")` returns `"ab"` even though `add` is annotated `int` (lab test).
- Checkers (mypy, pyright, and newer Rust-based ones such as ty and pyrefly) verify them statically. Libraries such as Pydantic, FastAPI, dataclasses and Typer *read* them at runtime.
- Typing is **gradual**: un-annotated code is `Any`, and you add types module by module.

**Senior view.** In a codebase that's large or long-lived, types are documentation that the checker verifies. They catch `None` handling bugs, wrong argument order, and refactors that miss a caller. Their payoff is highest at module boundaries: public functions, data models, and port interfaces.

---

## 54. The basics and `collections.abc`

```python
def total(prices: list[float]) -> float: ...           # built-in generics: 3.9+
def first(items: Iterable[T]) -> T | None: ...          # X | Y unions: 3.10+
config: dict[str, int | str] = {}
MAX_RETRIES: Final = 3
```

**Accept the most general type, return the most specific one.** Take parameters as `Iterable`, `Sequence`, `Mapping` (read-only, covariant) and return `list`/`dict`. A `list[int]` isn't a `list[float]` (lists are invariant), but it *is* a `Sequence[float]`.

---

## 55. `None`, unions and narrowing

```python
def find(uid: int) -> User | None: ...
user = find(1)
user.name            # error: Item "None" has no attribute "name"
if user is not None:
    user.name        # narrowed to User
```

Checkers narrow on `is None`, `isinstance`, `in` with `Literal`s, truthiness, `match`, and user-defined guards (topic 60). `assert x is not None` also narrows, but it disappears under `-O`. Use it for invariants, not input.

---

## 56. Generics with PEP 695 syntax (3.12)

```python
class Stack[T]:
    def push(self, item: T) -> Self: ...
    def pop(self) -> T: ...

def first[T](items: Iterable[T], default: T | None = None) -> T | None: ...
def max_by[T, K: SupportsLessThan](items: Iterable[T], key: Callable[[T], K]) -> T: ...  # bound
def minmax[T: (int, float)](values: Sequence[T]) -> tuple[T, T]: ...                    # constrained
type Pair[T] = tuple[T, T]                       # generic alias
type JSON = dict[str, JSON] | list[JSON] | str | int | float | bool | None   # recursive alias
```

The old spelling `T = TypeVar("T")` plus `Generic[T]` still works and is required before 3.12. PEP 695 type parameters exist at runtime (`Stack.__type_params__`), and `type` aliases are evaluated lazily (`JSON.__value__`). Variance is **inferred** for the new syntax.

---

## 57. Protocols as interfaces

```python
class Repository[T, ID](Protocol):
    def get(self, id: ID) -> T | None: ...
    def add(self, id: ID, item: T) -> None: ...

def rename(repo: Repository[User, int], ...) -> User: ...   # InMemoryUserRepo fits without inheriting
```

Protocols decouple the domain from infrastructure. Tests can pass any object with the right methods. `@runtime_checkable` enables `isinstance` checks, but those test only whether the methods exist, not their signatures.

---

## 58. Data shapes: `TypedDict`, `Literal`, `Final`, `NewType`

```python
class UserPayload(TypedDict):
    id: int
    name: str
    email: NotRequired[str]

Mode = Literal["r", "w"]
UserId = NewType("UserId", int)      # zero-cost distinct type: can't pass an OrderId by mistake
```

- `TypedDict` describes the dicts you already have (JSON). At runtime it's a plain `dict`, so **validate at the trust boundary** yourself, or use Pydantic.
- `Literal` plus `match` gives exhaustiveness checking: add `case _: assert_never(x)`.
- `ReadOnly` TypedDict items arrived in 3.13 (PEP 705).

---

## 59. Callables, `ParamSpec`, typed decorators

```python
def logged[**P, R](func: Callable[P, R]) -> Callable[P, R]:
    @functools.wraps(func)
    def wrapper(*args: P.args, **kwargs: P.kwargs) -> R:
        return func(*args, **kwargs)
    return wrapper
```

Without `ParamSpec`, a decorator typed `Callable[..., Any]` erases the signature, and every call site loses checking. `Concatenate[Request, P]` types decorators that add or remove a leading argument.

---

## 60. `overload`, `Self`, `TypeGuard`/`TypeIs`, `Never`

```python
@overload
def parse_number(text: str, as_float: Literal[True]) -> float: ...
@overload
def parse_number(text: str, as_float: Literal[False] = ...) -> int: ...
def parse_number(text, as_float=False): ...       # the one real implementation

def is_str_list(v: list[object]) -> TypeGuard[list[str]]: ...    # narrows in the True branch
```

- `Self` (3.11): fluent and builder methods, and `classmethod` constructors.
- `TypeIs` (3.13, PEP 742) narrows in **both** branches and is usually what you want. `TypeGuard` narrows only the true branch.
- `Never`/`NoReturn` mark functions that always raise. `assert_never` gives exhaustiveness checks.

---

## 61. Running a type checker in a real project

```toml
[tool.mypy]
python_version = "3.12"
strict = true                 # new code
[[tool.mypy.overrides]]
module = "legacy.*"
ignore_errors = true          # ratchet: tighten package by package
```

Adoption playbook:

1. Run the checker in CI on day one, even with loose settings.
2. Annotate public APIs and data models first.
3. Enable `strict` per package, and keep the `# type: ignore[code]` count visible.
4. Prefer stub packages (`types-requests`) over `ignore_missing_imports`.

pyright (used by Pylance) is faster and stricter on inference. mypy has the plugin ecosystem (Django, SQLAlchemy). Pick one per repo.

---

## 62. Annotations at runtime, and `from __future__ import annotations`

- 3.7–3.13: `from __future__ import annotations` stores every annotation as a **string** (PEP 563). That avoids forward-reference errors and import cost, but anything reading hints at runtime must call `typing.get_type_hints()`.
- 3.14: annotations are **evaluated lazily by default** (PEP 649/749, `annotationlib`), so forward references just work and the future import is deprecated.

**Lab findings (3.12).** With the future import:

- `typing.get_type_hints()` raises `NameError: name 'T' is not defined` for PEP 695 generic functions. Type parameters aren't in the module globals (fixed in 3.13 via `type_params`).
- `TypedDict.__required_keys__` ignores the string `"NotRequired[str]"`, and reports the key as required.

So, on 3.12, modules that use PEP 695 generics and runtime-inspected types (Pydantic models, TypedDicts, FastAPI signatures) should not use the future import.

---

### Check yourself

1. Why should a function parameter be `Sequence[float]` rather than `list[float]`?
2. Write a `retry` decorator type with `ParamSpec`. What does a caller lose without it?
3. `TypeGuard` vs `TypeIs`: which narrows the `else` branch?
4. Your FastAPI app breaks after adding `from __future__ import annotations` on 3.12. Why might that be?
