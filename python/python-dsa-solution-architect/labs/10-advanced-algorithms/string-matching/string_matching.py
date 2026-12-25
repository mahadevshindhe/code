"""Exact matching, single and multi-pattern. Overlapping matches are reported."""

from collections import deque
from collections.abc import Iterable, Iterator


def _require_pattern(pattern: str) -> None:
    if not pattern:
        raise ValueError("pattern must not be empty")


def kmp_search(text: str, pattern: str) -> Iterator[int]:
    """Knuth-Morris-Pratt. O(n + m) worst case and never re-reads text, so it can stream."""
    _require_pattern(pattern)
    # fallback[i]: longest proper prefix of pattern[: i + 1] that is also its suffix
    fallback = [0] * len(pattern)
    matched = 0
    for i in range(1, len(pattern)):
        while matched and pattern[i] != pattern[matched]:
            matched = fallback[matched - 1]
        matched += pattern[i] == pattern[matched]
        fallback[i] = matched
    matched = 0
    for i, char in enumerate(text):
        while matched and char != pattern[matched]:
            matched = fallback[matched - 1]
        matched += char == pattern[matched]
        if matched == len(pattern):
            yield i - matched + 1
            matched = fallback[matched - 1]


def rabin_karp_search(text: str, pattern: str) -> Iterator[int]:
    """Rolling hash. O(n + m) expected; the same idea drives content-defined chunking.

    A fixed base and modulus can be attacked with crafted collisions (O(n * m)).
    """
    _require_pattern(pattern)
    size, base, modulus = len(pattern), 257, (1 << 61) - 1
    if size > len(text):
        return
    target = window = 0
    for i in range(size):
        target = (target * base + ord(pattern[i])) % modulus
        window = (window * base + ord(text[i])) % modulus
    leading = pow(base, size - 1, modulus)
    for start in range(len(text) - size + 1):
        if window == target and text.startswith(pattern, start):
            yield start
        if start + size < len(text):
            window = (window - ord(text[start]) * leading) * base + ord(text[start + size])
            window %= modulus


class AhoCorasick:
    """Find many patterns in one pass: O(text + matches) after O(total pattern length) setup.

    Used for log signature scanning, content filtering and intrusion detection.
    """

    def __init__(self, patterns: Iterable[str]) -> None:
        self._next: list[dict[str, int]] = [{}]
        self._fail = [0]
        self._output: list[list[str]] = [[]]
        for pattern in dict.fromkeys(patterns):
            _require_pattern(pattern)
            state = 0
            for char in pattern:
                if char not in self._next[state]:
                    self._next[state][char] = len(self._next)
                    self._next.append({})
                    self._fail.append(0)
                    self._output.append([])
                state = self._next[state][char]
            self._output[state].append(pattern)
        queue = deque(self._next[0].values())
        while queue:
            state = queue.popleft()
            for char, child in self._next[state].items():
                self._fail[child] = self._step(self._fail[state], char)
                self._output[child] += self._output[self._fail[child]]
                queue.append(child)

    def _step(self, state: int, char: str) -> int:
        while state and char not in self._next[state]:
            state = self._fail[state]
        return self._next[state].get(char, 0)

    def search(self, text: str) -> Iterator[tuple[int, str]]:
        """Yield ``(start, pattern)`` in order of where matches end."""
        state = 0
        for i, char in enumerate(text, start=1):
            state = self._step(state, char)
            for pattern in self._output[state]:
                yield i - len(pattern), pattern
