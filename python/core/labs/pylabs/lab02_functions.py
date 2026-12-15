"""Lab 02 - Functions, closures and decorators (docs Level 2, topics 11-20)."""
from __future__ import annotations

import functools
import json
import time
from dataclasses import asdict, is_dataclass
from datetime import date, datetime
from decimal import Decimal
from typing import Callable


# --- parameters ------------------------------------------------------------
def clamp(value: float, /, *, lo: float, hi: float) -> float:
    """`value` is positional-only, `lo`/`hi` keyword-only: callers can't mix them up."""
    if lo > hi:
        raise ValueError("lo must be <= hi")
    return max(lo, min(value, hi))


def append_bad(item, bucket=[]):   # noqa: B006 - the classic bug, kept on purpose
    bucket.append(item)
    return bucket


def append_good(item, bucket=None):
    if bucket is None:
        bucket = []
    bucket.append(item)
    return bucket


# --- closures --------------------------------------------------------------
def make_counter(start: int = 0) -> Callable[[], int]:
    count = start

    def increment() -> int:
        nonlocal count   # without nonlocal, `count += 1` makes count local -> UnboundLocalError
        count += 1
        return count

    return increment


def multipliers_late_binding() -> list[Callable[[int], int]]:
    return [lambda x: x * i for i in range(3)]          # every lambda sees the final i == 2


def multipliers_fixed() -> list[Callable[[int], int]]:
    return [lambda x, i=i: x * i for i in range(3)]    # default arg captures i's value now


# --- decorators ------------------------------------------------------------
def retry(*, attempts: int = 3, exceptions: tuple[type[BaseException], ...] = (Exception,),
          delay: float = 0.0, backoff: float = 2.0, sleep: Callable[[float], None] = time.sleep):
    """Decorator factory: retry on the given exceptions with exponential backoff."""
    if attempts < 1:
        raise ValueError("attempts must be >= 1")

    def decorator(func):
        @functools.wraps(func)   # keep __name__, __doc__, __wrapped__ for debuggers, docs and inspect
        def wrapper(*args, **kwargs):
            wait = delay
            for attempt in range(1, attempts + 1):
                try:
                    return func(*args, **kwargs)
                except exceptions:
                    if attempt == attempts:
                        raise
                    sleep(wait)
                    wait *= backoff
        wrapper.attempts = attempts
        return wrapper

    return decorator


def call_counter(func):
    """Plain decorator with state stored on the wrapper."""
    @functools.wraps(func)
    def wrapper(*args, **kwargs):
        wrapper.calls += 1
        return func(*args, **kwargs)
    wrapper.calls = 0
    return wrapper


class memoize:
    """Class-based decorator. Keys on args only (must be hashable), unbounded: use functools.cache in real code."""

    def __init__(self, func) -> None:
        functools.update_wrapper(self, func)
        self.func = func
        self.cache: dict = {}

    def __call__(self, *args):
        if args not in self.cache:
            self.cache[args] = self.func(*args)
        return self.cache[args]

    def __get__(self, instance, owner):
        # without this, decorating a method loses `self`: class instances aren't descriptors by default
        return self if instance is None else functools.partial(self, instance)


@functools.lru_cache(maxsize=None)
def fib(n: int) -> int:
    return n if n < 2 else fib(n - 1) + fib(n - 2)


# --- single dispatch -------------------------------------------------------
@functools.singledispatch
def to_jsonable(obj):
    if is_dataclass(obj) and not isinstance(obj, type):
        return {k: to_jsonable(v) for k, v in asdict(obj).items()}
    raise TypeError(f"cannot serialise {type(obj).__name__}")


@to_jsonable.register
def _(obj: str | int | float | bool | None):
    return obj


@to_jsonable.register
def _(obj: Decimal):
    return str(obj)


@to_jsonable.register(date)   # datetime is a date subclass: dispatch picks the closest match
def _(obj):
    return obj.isoformat()


@to_jsonable.register
def _(obj: list | tuple | set | frozenset):
    return [to_jsonable(x) for x in obj]


@to_jsonable.register
def _(obj: dict):
    return {str(k): to_jsonable(v) for k, v in obj.items()}


def dumps(obj) -> str:
    return json.dumps(to_jsonable(obj), sort_keys=True)


# --- functional tools ------------------------------------------------------
def compose(*funcs: Callable) -> Callable:
    """compose(f, g, h)(x) == f(g(h(x)))."""
    return functools.reduce(lambda f, g: lambda x: f(g(x)), funcs, lambda x: x)


def timestamped(fmt: str = "%Y-%m-%d") -> Callable[[datetime], str]:
    return functools.partial(datetime.strftime, format=fmt)
