"""Structural types shared by the labs."""

from typing import Any, Protocol, TypeVar


class SupportsLessThan(Protocol):
    """Anything orderable with ``<``, the only comparison the labs rely on (as ``sorted`` does)."""

    def __lt__(self, other: Any, /) -> bool: ...


LT = TypeVar("LT", bound=SupportsLessThan)
