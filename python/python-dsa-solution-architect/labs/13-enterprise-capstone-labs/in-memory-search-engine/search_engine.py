"""Full-text search: inverted index, BM25 ranking, phrases and prefixes."""

import heapq
import math
import re
from collections import defaultdict

from trie import Trie

_WORD = re.compile(r"\w+")


def tokenize(text: str) -> list[str]:
    """Lowercase words. Real analyzers add stemming, synonyms and language rules."""
    return _WORD.findall(text.casefold())


class SearchEngine:
    """Maps each term to ``{document: positions}``.

    A query touches only its own terms' postings, never the whole corpus. Not thread-safe.
    """

    def __init__(self, k1: float = 1.5, b: float = 0.75) -> None:
        self._k1 = k1  # how quickly repeated terms stop adding score
        self._b = b  # how strongly long documents are penalized
        self._postings: Trie[dict[str, list[int]]] = Trie()
        self._terms: dict[str, list[str]] = {}  # document -> its tokens
        self._total_length = 0

    def __len__(self) -> int:
        return len(self._terms)

    def add(self, document: str, text: str) -> None:
        """Index a document, replacing any earlier version."""
        self.remove(document)
        tokens = self._terms[document] = tokenize(text)
        self._total_length += len(tokens)
        for position, term in enumerate(tokens):
            if term not in self._postings:
                self._postings[term] = {}
            self._postings[term].setdefault(document, []).append(position)

    def remove(self, document: str) -> None:
        """Forget a document; does nothing if it is unknown."""
        tokens = self._terms.pop(document, [])
        self._total_length -= len(tokens)
        for term in set(tokens):
            postings = self._postings[term]
            del postings[document]
            if not postings:
                del self._postings[term]

    def _documents(self, term: str) -> dict[str, list[int]]:
        return self._postings[term] if term in self._postings else {}

    def search(self, query: str, limit: int = 10) -> list[tuple[str, float]]:
        """Documents matching any term, best BM25 score first. Ties are ordered by name.

        A trailing ``*`` matches prefixes: ``micro*``.
        """
        terms: set[str] = set()
        for word in query.split():
            tokens = tokenize(word)
            if word.endswith("*") and tokens:
                terms.update(term for term, _ in self._postings.items(tokens.pop()))
            terms.update(tokens)
        scores: defaultdict[str, float] = defaultdict(float)
        for term in terms:
            postings = self._documents(term)
            rarity = math.log(1 + (len(self) - len(postings) + 0.5) / (len(postings) + 0.5))
            for document, positions in postings.items():
                relative_length = len(self._terms[document]) * len(self) / self._total_length
                damping = self._k1 * (1 - self._b + self._b * relative_length)
                frequency = len(positions)
                scores[document] += rarity * frequency * (self._k1 + 1) / (frequency + damping)
        return heapq.nsmallest(limit, scores.items(), key=lambda item: (-item[1], item[0]))

    def phrase(self, text: str) -> set[str]:
        """Documents containing the words next to each other, in order."""
        terms = tokenize(text)
        if not terms:
            return set()
        postings = [self._documents(term) for term in terms]
        candidates = set(postings[0]).intersection(*postings[1:])
        return {
            document
            for document in candidates
            if set.intersection(
                *({p - offset for p in found[document]} for offset, found in enumerate(postings))
            )
        }
