import random
from collections import Counter

import pytest
from advanced_solutions import merge_identities, redact, smallest_period
from bit_manipulation import BitmapIndex, is_power_of_two, submasks, unpaired
from randomized_algorithms import greedy_set_cover, is_probable_prime, vertex_cover
from sketches import CountMinSketch, HyperLogLog, reservoir_sample
from string_matching import AhoCorasick, kmp_search, rabin_karp_search
from union_find import UnionFind


def naive(text: str, pattern: str) -> list[int]:
    return [i for i in range(len(text) - len(pattern) + 1) if text.startswith(pattern, i)]


def test_string_matching_matches_naive() -> None:
    rng = random.Random(1)
    for _ in range(500):
        text = "".join(rng.choices("ab", k=rng.randrange(30)))
        patterns = {"".join(rng.choices("ab", k=rng.randint(1, 5))) for _ in range(4)}
        for pattern in patterns:
            assert list(kmp_search(text, pattern)) == naive(text, pattern)
            assert list(rabin_karp_search(text, pattern)) == naive(text, pattern)
        expected = sorted((i, p) for p in patterns for i in naive(text, p))
        assert sorted(AhoCorasick(patterns).search(text)) == expected
    for bad in (lambda: list(kmp_search("a", "")), lambda: AhoCorasick([""])):
        with pytest.raises(ValueError):
            bad()


def test_union_find() -> None:
    sets: UnionFind[int] = UnionFind()
    assert sets.union(1, 2) and sets.union(3, 4) and sets.union(2, 3)
    assert not sets.union(1, 4)
    assert sets.connected(1, 4) and not sets.connected(1, 5)
    assert sets.set_count() == 2


def test_bits() -> None:
    assert [n for n in range(-1, 20) if is_power_of_two(n)] == [1, 2, 4, 8, 16]
    assert unpaired([4, 1, 2, 1, 2]) == 4
    assert list(submasks(0b101)) == [0b101, 0b100, 0b001, 0]
    index = BitmapIndex()
    index.add(0, region="eu", status="open")
    index.add(3, region="eu", status="closed")
    index.add(70, region="eu", status="open")
    assert index.where(region="eu", status="open") == [0, 70]
    assert index.where(region="mars") == []
    with pytest.raises(ValueError):
        index.where()


def test_reservoir_sample_is_uniform() -> None:
    rng = random.Random(2)
    counts = Counter(x for _ in range(10_000) for x in reservoir_sample(range(10), 3, rng))
    assert all(2_800 < counts[i] < 3_200 for i in range(10))
    assert reservoir_sample([1, 2], 5, rng) == [1, 2]


def test_count_min_never_undercounts() -> None:
    rng = random.Random(3)
    truth = Counter(str(int(rng.paretovariate(1))) for _ in range(5_000))
    sketch = CountMinSketch(epsilon=0.005, delta=0.01)
    for item, count in truth.items():
        sketch.add(item, count)
    errors = [sketch.estimate(item) - count for item, count in truth.items()]
    assert min(errors) >= 0
    assert sum(error > 0.005 * 5_000 for error in errors) <= 0.01 * len(errors) + 1


@pytest.mark.parametrize("distinct", [0, 100, 30_000])
def test_hyperloglog_error_and_merge(distinct: int) -> None:
    left, right = HyperLogLog(12), HyperLogLog(12)
    for i in range(distinct):
        (left if i % 2 else right).add(str(i))
        left.add(str(i // 2))  # duplicates must not matter
    left.merge(right)
    assert left.count() == pytest.approx(distinct, rel=0.06)
    with pytest.raises(ValueError):
        left.merge(HyperLogLog(10))


def test_randomized_and_approximation() -> None:
    primes = [n for n in range(2_000) if n > 1 and all(n % d for d in range(2, int(n**0.5) + 1))]
    assert [n for n in range(-1, 2_000) if is_probable_prime(n)] == primes
    assert is_probable_prime(2**127 - 1) and not is_probable_prime(561 * (2**61 - 1))
    edges = [(0, i) for i in range(1, 6)]
    cover = vertex_cover(edges)
    assert all(a in cover or b in cover for a, b in edges) and len(cover) <= 2
    regions = {"x": {1, 2, 3}, "y": {3, 4}, "z": {4}}
    assert greedy_set_cover({1, 2, 3, 4}, regions) == ["x", "y"]
    assert greedy_set_cover(set(), {}) == []
    with pytest.raises(ValueError):
        greedy_set_cover({9}, regions)


def test_exercises() -> None:
    assert smallest_period("abcabc") == "abc"
    assert smallest_period("aba") == "aba"
    assert smallest_period("") == ""
    assert redact("key=abcab!", ["abc", "cab"]) == "key=*****!"
    groups = merge_identities({"a": ["1", "2"], "b": ["2"], "c": ["3"], "d": []})
    assert sorted(map(sorted, groups)) == [["a", "b"], ["c"], ["d"]]
    assert len(merge_identities({"a": ["b"], "b": ["x"]})) == 2  # names are not identifiers
