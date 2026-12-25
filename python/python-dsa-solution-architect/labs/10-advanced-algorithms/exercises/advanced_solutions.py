"""Solutions to the level 10 exercises (problem statements are in the level README)."""

from collections.abc import Iterable, Mapping

from string_matching import AhoCorasick, kmp_search
from union_find import UnionFind


def smallest_period(text: str) -> str:
    """Shortest string that repeats to form ``text``: find text inside itself doubled. O(n)."""
    if not text:
        return ""
    return text[: next(kmp_search((text + text)[1:], text)) + 1]


def redact(text: str, secrets: Iterable[str]) -> str:
    """Mask every occurrence of every secret, overlaps included."""
    masked = list(text)
    for start, secret in AhoCorasick(secrets).search(text):
        masked[start : start + len(secret)] = "*" * len(secret)
    return "".join(masked)


def merge_identities(accounts: Mapping[str, Iterable[str]]) -> list[set[str]]:
    """Group accounts that share any identifier (email, device), directly or transitively."""
    sets: UnionFind[tuple[str, str]] = UnionFind()
    for account, identifiers in accounts.items():
        sets.find(("account", account))
        for identifier in identifiers:
            sets.union(("account", account), ("id", identifier))
    groups: dict[tuple[str, str], set[str]] = {}
    for account in accounts:
        groups.setdefault(sets.find(("account", account)), set()).add(account)
    return list(groups.values())
