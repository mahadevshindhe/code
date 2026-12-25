import random
import subprocess
import sys
from collections import Counter
from pathlib import Path

import pytest
import stable_hash as stable_hash_module
from bloom_filter import BloomFilter
from hash_ring import HashRing
from hash_tables import ChainedHashMap, OpenAddressingHashMap
from hashing_solutions import group_anagrams, longest_consecutive_run, two_sum
from stable_hash import stable_hash


@pytest.mark.parametrize("map_type", [ChainedHashMap, OpenAddressingHashMap])
@pytest.mark.parametrize("spread", [1, 1024], ids=["mixed", "colliding"])
def test_hash_maps_match_dict(
    map_type: type[ChainedHashMap[int, int]] | type[OpenAddressingHashMap[int, int]], spread: int
) -> None:
    rng = random.Random(1)
    table, model = map_type(), dict[int, int]()
    for step in range(5_000):
        key = rng.randrange(60) * spread
        if rng.random() < 0.5:
            table[key] = model[key] = step
        elif key in model:
            del table[key], model[key]
        else:
            with pytest.raises(KeyError):
                del table[key]
        assert len(table) == len(model)
        assert table.get(key) == model.get(key)
    assert dict(table) == model


def test_tombstones_do_not_grow_the_table() -> None:
    table: OpenAddressingHashMap[int, int] = OpenAddressingHashMap()
    for key in range(10_000):
        table[key] = key
        del table[key]
    assert len(table._keys) <= 16
    assert 5 not in table


def test_stable_hash_agrees_across_processes() -> None:
    folder = Path(stable_hash_module.__file__).parent
    code = "from stable_hash import stable_hash; print(stable_hash('key', 3))"
    other = subprocess.run(
        [sys.executable, "-c", code], cwd=folder, capture_output=True, text=True, check=True
    )
    assert int(other.stdout) == stable_hash(b"key", 3) != stable_hash("key", 4)


def test_bloom_filter() -> None:
    bloom = BloomFilter(2_000, 0.01)
    for i in range(2_000):
        bloom.add(f"in-{i}")
    assert all(f"in-{i}" in bloom for i in range(2_000))
    assert sum(f"out-{i}" in bloom for i in range(10_000)) / 10_000 < 0.02
    other = BloomFilter(2_000, 0.01)
    other.add("elsewhere")
    merged = bloom.union(other)
    assert "elsewhere" in merged and "in-5" in merged
    with pytest.raises(ValueError):
        bloom.union(BloomFilter(10))
    with pytest.raises(ValueError):
        BloomFilter(0)


def test_ring_balance_and_minimal_movement() -> None:
    ring = HashRing(["a", "b", "c", "d"], vnodes=200)
    keys = [f"key-{i}" for i in range(8_000)]
    before = {key: ring.node_for(key) for key in keys}
    assert all(1_400 < count < 2_700 for count in Counter(before.values()).values())
    ring.add("e")
    after = {key: ring.node_for(key) for key in keys}
    moved = [key for key in keys if before[key] != after[key]]
    assert 0.1 < len(moved) / len(keys) < 0.3
    assert {after[key] for key in moved} == {"e"}
    ring.remove("e")
    assert {key: ring.node_for(key) for key in keys} == before


def test_ring_replicas_and_errors() -> None:
    ring = HashRing(["a", "b", "c"])
    assert set(ring.nodes_for("k", 3)) == ring.nodes
    assert ring.nodes_for("k", 2)[0] == ring.node_for("k")
    for bad in (0, 4):
        with pytest.raises(ValueError):
            ring.nodes_for("k", bad)
    with pytest.raises(ValueError):
        ring.add("a")
    with pytest.raises(KeyError):
        ring.remove("zzz")
    with pytest.raises(ValueError):
        HashRing().node_for("k")
    ring.add("big", weight=3)
    counts = Counter(ring.node_for(str(i)) for i in range(6_000))
    assert counts["big"] > 2 * counts["a"]


def test_exercises() -> None:
    assert two_sum([3, 2, 4], 6) == (1, 2)
    assert two_sum([3], 6) is None
    assert group_anagrams(["eat", "tan", "ate"]) == [["eat", "ate"], ["tan"]]
    assert longest_consecutive_run([100, 4, 200, 1, 3, 2, 2]) == 4
    assert longest_consecutive_run([]) == 0
