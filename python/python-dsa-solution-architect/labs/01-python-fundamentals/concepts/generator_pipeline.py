"""Lazy pipelines: constant memory regardless of input size."""

from collections.abc import Generator, Iterable, Iterator
from itertools import islice
from typing import TypeVar

T = TypeVar("T")


def chunked(items: Iterable[T], size: int) -> Iterator[list[T]]:
    """Yield lists of up to ``size`` items. O(size) memory."""
    if size < 1:
        raise ValueError("size must be at least 1")
    iterator = iter(items)
    while chunk := list(islice(iterator, size)):
        yield chunk


def parse_key_values(lines: Iterable[str]) -> Iterator[dict[str, str]]:
    """Parse ``a=1 b=2`` lines lazily, skipping blanks and ignoring tokens without ``=``."""
    for line in lines:
        record = dict(token.split("=", 1) for token in line.split() if "=" in token)
        if record:
            yield record


def running_mean() -> Generator[float, float, None]:
    """Coroutine: prime with ``next()``, then ``send`` values to get the mean so far."""
    mean, count = 0.0, 0
    while True:
        value = yield mean
        count += 1
        mean += (value - mean) / count
