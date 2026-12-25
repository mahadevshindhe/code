"""Standard collections applied to everyday architecture tasks."""

from collections import ChainMap, Counter, defaultdict
from collections.abc import Callable, Hashable, Iterable, Mapping
from typing import Any, TypeVar

T = TypeVar("T")
K = TypeVar("K", bound=Hashable)


def group_by(items: Iterable[T], key: Callable[[T], K]) -> dict[K, list[T]]:
    """Group without sorting first, unlike ``itertools.groupby``. O(n) time and space."""
    groups: defaultdict[K, list[T]] = defaultdict(list)
    for item in items:
        groups[key(item)].append(item)
    return dict(groups)


def top_k(items: Iterable[K], k: int) -> list[tuple[K, int]]:
    """Return the ``k`` most frequent items. O(n + u log k) for ``u`` distinct items."""
    return Counter(items).most_common(k)


def layered_config(*layers: Mapping[str, Any]) -> ChainMap[str, Any]:
    """Resolve settings from the first layer that has them, e.g. ``(env, file, defaults)``.

    Layers are copied, so writes to the result never leak into the sources.
    """
    return ChainMap(*(dict(layer) for layer in layers))
