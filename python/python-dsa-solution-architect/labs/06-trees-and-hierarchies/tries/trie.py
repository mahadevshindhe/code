"""Prefix tree over strings."""

from collections.abc import Iterator
from typing import Any, Generic, TypeVar

V = TypeVar("V")
_MISSING: Any = object()


class _TrieNode:
    __slots__ = ("children", "value")

    def __init__(self) -> None:
        self.children: dict[str, _TrieNode] = {}
        self.value: Any = _MISSING


class Trie(Generic[V]):
    """Map from string to value. Lookup is O(len(key)), independent of the number of keys.

    Costs far more memory than a dict or sorted list; worth it for prefix queries, or for
    longest-prefix matching as in IP and API-gateway routing.
    """

    def __init__(self) -> None:
        self._root = _TrieNode()
        self._size = 0

    def __len__(self) -> int:
        return self._size

    def _find(self, prefix: str) -> _TrieNode | None:
        node: _TrieNode | None = self._root
        for char in prefix:
            if node is None:
                return None
            node = node.children.get(char)
        return node

    def __contains__(self, key: str) -> bool:
        node = self._find(key)
        return node is not None and node.value is not _MISSING

    def __getitem__(self, key: str) -> V:
        node = self._find(key)
        if node is None or node.value is _MISSING:
            raise KeyError(key)
        value: V = node.value
        return value

    def __setitem__(self, key: str, value: V) -> None:
        node = self._root
        for char in key:
            node = node.children.setdefault(char, _TrieNode())
        self._size += node.value is _MISSING
        node.value = value

    def __delitem__(self, key: str) -> None:
        """Remove a key and prune branches that no longer lead anywhere."""
        path = [self._root]
        for char in key:
            child = path[-1].children.get(char)
            if child is None:
                raise KeyError(key)
            path.append(child)
        if path[-1].value is _MISSING:
            raise KeyError(key)
        path[-1].value = _MISSING
        self._size -= 1
        for depth in range(len(key), 0, -1):
            if path[depth].children or path[depth].value is not _MISSING:
                break
            del path[depth - 1].children[key[depth - 1]]

    def items(self, prefix: str = "") -> Iterator[tuple[str, V]]:
        """Yield matching entries in lexicographic order."""
        start = self._find(prefix)
        stack = [(prefix, start)] if start else []
        while stack:
            key, node = stack.pop()
            if node.value is not _MISSING:
                yield key, node.value
            stack.extend((key + c, node.children[c]) for c in sorted(node.children, reverse=True))

    def longest_prefix(self, text: str) -> str | None:
        """Return the longest stored key that is a prefix of ``text``."""
        node, best = self._root, "" if self._root.value is not _MISSING else None
        for i, char in enumerate(text, start=1):
            if char not in node.children:
                break
            node = node.children[char]
            if node.value is not _MISSING:
                best = text[:i]
        return best
