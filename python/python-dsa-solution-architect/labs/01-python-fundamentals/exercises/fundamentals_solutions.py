"""Solutions to the level 1 exercises (problem statements are in the level README)."""

import functools
import time
from collections.abc import Callable, Hashable, Iterable, Iterator
from typing import Any, TypeVar

R = TypeVar("R")


def flatten(nested: Iterable[Any]) -> Iterator[Any]:
    """Flatten arbitrarily deep lists/tuples with an explicit stack, so depth is not limited."""
    stack = [iter(nested)]
    while stack:
        for item in stack[-1]:
            if isinstance(item, list | tuple):
                stack.append(iter(item))
                break
            yield item
        else:
            stack.pop()


def ttl_cache(
    ttl: float, clock: Callable[[], float] = time.monotonic
) -> Callable[[Callable[..., R]], Callable[..., R]]:
    """Cache results per positional arguments for ``ttl`` seconds.

    shortcut: entries are only replaced, never evicted; bound the size for open-ended keys.
    """

    def decorate(func: Callable[..., R]) -> Callable[..., R]:
        entries: dict[tuple[Hashable, ...], tuple[float, R]] = {}

        @functools.wraps(func)
        def wrapper(*args: Hashable) -> R:
            now = clock()
            hit = entries.get(args)
            if hit is not None and now < hit[0]:
                return hit[1]
            result = func(*args)
            entries[args] = (now + ttl, result)
            return result

        return wrapper

    return decorate
