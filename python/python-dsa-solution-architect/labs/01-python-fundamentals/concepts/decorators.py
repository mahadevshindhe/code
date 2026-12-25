"""Decorators for cross-cutting concerns, with full signature preservation."""

import functools
import random
import time
from collections.abc import Callable
from typing import ParamSpec, TypeVar

P = ParamSpec("P")
R = TypeVar("R")


def retry(
    attempts: int = 3,
    base_delay: float = 0.1,
    exceptions: tuple[type[Exception], ...] = (Exception,),
    sleep: Callable[[float], None] = time.sleep,
) -> Callable[[Callable[P, R]], Callable[P, R]]:
    """Retry with exponential backoff and full jitter; re-raise the last failure.

    Jitter spreads clients out so a recovering dependency is not hit by a synchronized wave.
    Only wrap idempotent operations.
    """
    if attempts < 1:
        raise ValueError("attempts must be at least 1")

    def decorate(func: Callable[P, R]) -> Callable[P, R]:
        @functools.wraps(func)
        def wrapper(*args: P.args, **kwargs: P.kwargs) -> R:
            for attempt in range(attempts - 1):
                try:
                    return func(*args, **kwargs)
                except exceptions:
                    sleep(random.uniform(0, base_delay * 2**attempt))
            return func(*args, **kwargs)

        return wrapper

    return decorate
