"""Lab 06 - Type hints (docs Level 6, topics 53-62). Uses Python 3.12 syntax (PEP 695).

Type hints don't change runtime behaviour; the tests check runtime behaviour and, if mypy
is installed, that the module type-checks under --strict.

No `from __future__ import annotations` here: on 3.12 it breaks get_type_hints() for PEP 695
generics and hides NotRequired from TypedDict.__required_keys__ (see docs topic 62).
"""

import functools
from collections.abc import Callable, Iterable, Iterator, Sequence
from dataclasses import dataclass
from typing import (Any, Final, Literal, NotRequired, Protocol, Self, TypedDict, TypeGuard,
                    overload)

MAX_RETRIES: Final = 3

type JSON = dict[str, JSON] | list[JSON] | str | int | float | bool | None   # recursive alias (3.12)
type Pair[T] = tuple[T, T]


# --- generic classes and functions (PEP 695) -------------------------------
class Stack[T]:
    def __init__(self) -> None:
        self._items: list[T] = []

    def push(self, item: T) -> Self:   # Self: subclasses' push returns the subclass
        self._items.append(item)
        return self

    def pop(self) -> T:
        if not self._items:
            raise IndexError("pop from empty stack")
        return self._items.pop()

    def peek(self) -> T | None:
        return self._items[-1] if self._items else None

    def __len__(self) -> int:
        return len(self._items)

    def __iter__(self) -> Iterator[T]:
        return reversed(self._items)


def first[T](items: Iterable[T], default: T | None = None) -> T | None:
    return next(iter(items), default)


def swap[A, B](pair: tuple[A, B]) -> tuple[B, A]:
    return pair[1], pair[0]


def minmax[T: (int, float)](values: Sequence[T]) -> Pair[T]:   # constrained type variable
    if not values:
        raise ValueError("empty sequence")
    return min(values), max(values)


# --- protocols as bounds ----------------------------------------------------
class SupportsLessThan(Protocol):
    def __lt__(self, other: Any, /) -> bool: ...


def max_by[T, K: SupportsLessThan](items: Iterable[T], key: Callable[[T], K]) -> T:
    best: T | None = None
    best_key: K | None = None
    for item in items:
        k = key(item)
        if best_key is None or best_key < k:
            best, best_key = item, k
    if best is None:
        raise ValueError("empty iterable")
    return best


class Repository[T, ID](Protocol):
    def get(self, id: ID) -> T | None: ...
    def add(self, id: ID, item: T) -> None: ...


@dataclass
class User:
    id: int
    name: str


class InMemoryUserRepo:   # satisfies Repository[User, int] structurally
    def __init__(self) -> None:
        self._data: dict[int, User] = {}

    def get(self, id: int) -> User | None:
        return self._data.get(id)

    def add(self, id: int, item: User) -> None:
        self._data[id] = item


def rename(repo: Repository[User, int], id: int, name: str) -> User:
    user = repo.get(id)
    if user is None:
        raise KeyError(id)
    user.name = name
    return user


# --- TypedDict, Literal, overload, TypeGuard --------------------------------
class UserPayload(TypedDict):
    id: int
    name: str
    email: NotRequired[str]


def parse_user(raw: dict[str, object]) -> UserPayload:
    """TypedDict is just a dict at runtime: the validation at this trust boundary is ours to write."""
    if not isinstance(raw.get("id"), int) or not isinstance(raw.get("name"), str):
        raise ValueError("id:int and name:str are required")
    payload: UserPayload = {"id": raw["id"], "name": raw["name"]}  # type: ignore[typeddict-item]
    if isinstance(raw.get("email"), str):
        payload["email"] = raw["email"]  # type: ignore[typeddict-item]
    return payload


Mode = Literal["r", "w"]


def open_mode(mode: Mode) -> str:
    return {"r": "read", "w": "write"}[mode]


@overload
def parse_number(text: str, as_float: Literal[True]) -> float: ...
@overload
def parse_number(text: str, as_float: Literal[False] = ...) -> int: ...
def parse_number(text: str, as_float: bool = False) -> int | float:
    return float(text) if as_float else int(text)


def is_str_list(values: list[object]) -> TypeGuard[list[str]]:
    return all(isinstance(v, str) for v in values)


def join_if_strings(values: list[object]) -> str | None:
    if is_str_list(values):
        return ",".join(values)   # narrowed to list[str]
    return None


# --- ParamSpec: decorators that keep the signature ---------------------------
def logged[**P, R](func: Callable[P, R]) -> Callable[P, R]:
    calls: list[str] = []

    @functools.wraps(func)
    def wrapper(*args: P.args, **kwargs: P.kwargs) -> R:
        calls.append(func.__name__)
        return func(*args, **kwargs)

    wrapper.calls = calls  # type: ignore[attr-defined]
    return wrapper


@logged
def add(a: int, b: int = 0) -> int:
    return a + b


def walk(value: JSON, depth: int = 0) -> int:
    """Max nesting depth of a JSON value: the recursive alias drives the type checker here."""
    if isinstance(value, dict):
        return max((walk(v, depth + 1) for v in value.values()), default=depth + 1)
    if isinstance(value, list):
        return max((walk(v, depth + 1) for v in value), default=depth + 1)
    return depth
