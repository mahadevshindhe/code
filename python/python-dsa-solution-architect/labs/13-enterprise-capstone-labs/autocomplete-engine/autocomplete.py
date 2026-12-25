"""Search suggestions ranked by popularity."""

import heapq


class _Node:
    __slots__ = ("children", "top")

    def __init__(self) -> None:
        self.children: dict[str, _Node] = {}
        self.top: list[str] = []  # best terms below this prefix


class AutocompleteEngine:
    """Trie that stores each prefix's top ``k`` terms, so a query costs O(len(prefix)).

    Writes pay O(len(term) * k log k) instead, a good trade when reads dominate. Because scores
    only grow, updating the lists along one path keeps every list exact.
    """

    def __init__(self, k: int = 5) -> None:
        if k < 1:
            raise ValueError("k must be at least 1")
        self._k = k
        self._root = _Node()
        self._scores: dict[str, int] = {}

    @staticmethod
    def _normalize(text: str) -> str:
        return " ".join(text.casefold().split())

    def record(self, term: str, count: int = 1) -> None:
        """Register ``count`` more searches for a term."""
        if count < 1:
            raise ValueError("count must be at least 1")
        term = self._normalize(term)
        if not term:
            return
        self._scores[term] = self._scores.get(term, 0) + count
        node = self._root
        self._promote(node, term)
        for char in term:
            node = node.children.setdefault(char, _Node())
            self._promote(node, term)

    def _promote(self, node: _Node, term: str) -> None:
        candidates = {*node.top, term}
        node.top = heapq.nsmallest(self._k, candidates, key=lambda t: (-self._scores[t], t))

    def suggest(self, prefix: str) -> list[str]:
        """Most searched terms first, ties alphabetical. An empty prefix gives overall trends."""
        node = self._root
        for char in " ".join(prefix.casefold().split()) + " " * self._ends_word(prefix):
            if char not in node.children:
                return []
            node = node.children[char]
        return node.top[:]

    @staticmethod
    def _ends_word(prefix: str) -> bool:
        """A trailing space means the last word is finished: "new " must not match "news"."""
        return bool(prefix.strip()) and prefix[-1].isspace()
