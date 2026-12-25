"""Capstones exercised end to end, together with the lab modules they build on."""

import asyncio
import csv
import json
import random
import subprocess
import sys
from collections import Counter, defaultdict
from pathlib import Path

import pytest
from autocomplete import AutocompleteEngine
from cache_cluster import CacheCluster, Stats
from dataset_processor import sum_by_key, top_keys
from dependency_analyzer import DependencyAnalyzer
from duplicate_detector import DuplicateDetector
from kv_store import KeyValueStore
from labs import ROOT
from log_analytics import LatencyHistogram, LogAnalytics
from rate_limiters import RateLimiter, SlidingWindowCounter, SlidingWindowLog, TokenBucket
from search_engine import SearchEngine
from topological_sort import CycleError
from workflow_scheduler import Status, Task, WorkflowScheduler


class Clock:
    now = 0.0

    def __call__(self) -> float:
        return self.now


@pytest.mark.parametrize("limiter_type", [TokenBucket, SlidingWindowLog, SlidingWindowCounter])
def test_rate_limiters_share_basics(limiter_type: type[RateLimiter]) -> None:
    clock = Clock()
    limiter = limiter_type(3, 10, clock)
    assert [limiter.allow("a").allowed for _ in range(4)] == [True, True, True, False]
    assert limiter.allow("b").allowed  # clients are independent
    rejected = limiter.allow("a")
    assert 0 < rejected.retry_after <= 10
    clock.now = 20.0
    assert limiter.allow("a").allowed
    with pytest.raises(ValueError):
        limiter_type(0, 1)


def test_rate_limiter_characteristics() -> None:
    clock = Clock()
    bucket, log = TokenBucket(2, 10, clock), SlidingWindowLog(2, 10, clock)
    for limiter in (bucket, log):
        limiter.allow("a")
        limiter.allow("a")
    clock.now = 5.0
    assert bucket.allow("a").allowed  # refilled one token
    assert log.allow("a").retry_after == 5
    rng = random.Random(1)
    accepted = []
    for _ in range(500):
        clock.now += rng.random() * 3
        if log.allow("z").allowed:
            accepted.append(clock.now)
    assert all(later - earlier >= 10 for earlier, later in zip(accepted, accepted[2:]))


def test_cache_cluster() -> None:
    keys = [f"k{i}" for i in range(600)]

    def hit_ratio(cluster: CacheCluster) -> float:
        cluster.stats = Stats()
        assert all(cluster.get_or_load(key, str.upper) == key.upper() for key in keys)
        return cluster.stats.hit_ratio

    single = CacheCluster("abc", node_capacity=600)
    replicated = CacheCluster("abc", node_capacity=600, replicas=2)
    for cluster in (single, replicated):
        assert hit_ratio(cluster) == 0
        assert hit_ratio(cluster) == 1
        cluster.fail_node("b")
    assert 0.4 < hit_ratio(single) < 0.9
    assert hit_ratio(replicated) == 1
    replicated.invalidate("k1")
    assert replicated.get_or_load("k1", lambda _: "fresh") == "fresh"
    tiny = CacheCluster("a", node_capacity=2)
    for key in "xyz":
        tiny.get_or_load(key, str.upper)
    assert tiny.stats.evictions == 1


def test_log_analytics() -> None:
    analytics = LogAnalytics()
    analytics.ingest(
        [
            "2025-01-01T00:00:01+00:00 GET /a?x=1 200 10",
            "2025-01-01T00:00:59+00:00 GET /a?x=2 503 20.5",
            "2025-01-01T00:01:00+00:00 GET /b 404 30",
            "2025-99-01T00:01:00+00:00 GET /b 200 30",
            "garbage",
            "",
        ]
    )
    assert analytics.top_endpoints(5) == [("GET /a", 2), ("GET /b", 1)]
    assert (analytics.error_rate("GET /a"), analytics.error_rate("GET /b")) == (0.5, 0)
    assert analytics.malformed == 2
    assert list(analytics.per_minute.values()) == [2, 1]


def test_latency_histogram_accuracy_and_merge() -> None:
    rng = random.Random(1)
    values = [rng.lognormvariate(3, 1) for _ in range(5_000)]
    left, right = LatencyHistogram(), LatencyHistogram()
    for i, value in enumerate(values):
        (left if i % 2 else right).add(value)
    left.merge(right)
    values.sort()
    for p in (50, 95, 99):
        assert left.percentile(p) == pytest.approx(values[p * 50 - 1], rel=0.026)


def test_dependency_analyzer() -> None:
    services = json.loads((ROOT / "data/sample/services.json").read_text(encoding="utf-8"))
    analyzer = DependencyAnalyzer(services)
    assert analyzer.cycles() == []
    waves = analyzer.startup_waves()
    level = {name: i for i, wave in enumerate(waves) for name in wave}
    assert all(level[d] < level[s] for s, needs in services.items() for d in needs)
    assert analyzer.blast_radius("payments") == {"orders": 1, "gateway": 2, "web": 3, "mobile": 3}
    assert analyzer.riskiest(1) == [("events", 8)]
    looped = DependencyAnalyzer({"a": ["b"], "b": ["a"], "c": ["c"], "d": ["a"]})
    assert sorted(map(sorted, looped.cycles())) == [["a", "b"], ["c"]]
    with pytest.raises(CycleError):
        looped.startup_waves()


def test_autocomplete_matches_full_ranking() -> None:
    rng = random.Random(1)
    engine, truth = AutocompleteEngine(k=3), Counter[str]()
    for _ in range(3_000):
        term = "".join(rng.choices("abc", k=rng.randint(1, 4)))
        engine.record(term)
        truth[term] += 1
    for prefix in ("", "a", "ab", "abc", "zz"):
        matching = [t for t in truth if t.startswith(prefix)]
        assert engine.suggest(prefix) == sorted(matching, key=lambda t: (-truth[t], t))[:3]


def test_autocomplete_normalizes() -> None:
    engine = AutocompleteEngine()
    engine.record("  New   York ")
    engine.record("news", 5)
    engine.record("   ")
    assert engine.suggest("NEW") == ["news", "new york"]
    assert engine.suggest("new ") == ["new york"]


def test_duplicate_detector_persists(tmp_path: Path) -> None:
    database = tmp_path / "seen.db"
    with DuplicateDetector(database, 1_000) as detector:
        assert not any(detector.is_duplicate(f"event-{i}".encode()) for i in range(1_000))
        assert detector.lookups < 50  # the filter answered nearly everything
        assert all(detector.is_duplicate(f"event-{i}".encode()) for i in range(1_000))
    with DuplicateDetector(database, 1_000) as reopened:
        assert reopened.is_duplicate(b"event-7")
        assert not reopened.is_duplicate(b"unseen")


def test_duplicate_detector_survives_false_positives() -> None:
    with DuplicateDetector(":memory:", expected_records=1) as detector:  # badly undersized
        assert not any(detector.is_duplicate(str(i).encode()) for i in range(300))
        assert detector.lookups > 100


def test_workflow_order_priority_retry_and_skip(capsys: pytest.CaptureFixture[str]) -> None:
    ran: list[str] = []
    attempts: defaultdict[str, int] = defaultdict(int)

    def task(name: str, *needs: str, fail: int = 0, priority: int = 0, retries: int = 0) -> Task:
        async def action() -> None:
            attempts[name] += 1
            if attempts[name] <= fail:
                raise RuntimeError(name)
            ran.append(name)

        return Task(name, action, needs, priority, retries)

    tasks = [
        task("low"),
        task("high", priority=5),
        task("flaky", "high", fail=1, retries=1, priority=9),
        task("broken", fail=9),
        task("child", "broken", "low"),
        task("grandchild", "child", "flaky"),
    ]
    statuses = asyncio.run(WorkflowScheduler(tasks, workers=1).run())
    assert ran == ["high", "flaky", "low"]
    assert statuses == {
        "low": Status.SUCCEEDED,
        "high": Status.SUCCEEDED,
        "flaky": Status.SUCCEEDED,
        "broken": Status.FAILED,
        "child": Status.SKIPPED,
        "grandchild": Status.SKIPPED,
    }
    assert "broken" in capsys.readouterr().out


def test_workflow_parallelism_and_validation() -> None:
    active = peak = 0

    async def work() -> None:
        nonlocal active, peak
        active += 1
        peak = max(peak, active)
        await asyncio.sleep(0.01)
        active -= 1

    asyncio.run(WorkflowScheduler([Task(str(i), work) for i in range(9)], workers=3).run())
    assert peak == 3
    assert asyncio.run(WorkflowScheduler([]).run()) == {}
    with pytest.raises(ValueError, match="unknown"):
        WorkflowScheduler([Task("a", work, ("ghost",))])
    with pytest.raises(ValueError, match="duplicate"):
        WorkflowScheduler([Task("a", work), Task("a", work)])
    with pytest.raises(CycleError):
        WorkflowScheduler([Task("a", work, ("b",)), Task("b", work, ("a",))])


def test_kv_store_tolerates_failures() -> None:
    store = KeyValueStore(shards=3, replicas=3)
    data = {f"key-{i}": str(i) for i in range(30)}
    for key, value in data.items():
        store.put(key, value)
    assert len({store.shard_for(key) for key in data}) == 3
    for shard in store.shards.values():
        shard.crash(shard.elect().name)
    assert {key: store.get(key) for key in data} == data
    store.delete("key-1")
    assert store.get("key-1") is None

    broken = store.shards[store.shard_for("key-2")]
    broken.crash(next(name for name in broken.nodes if name not in broken.down))
    with pytest.raises(TimeoutError):
        store.get("key-2")
    healthy = next(
        k for k in data if store.shard_for(k) != store.shard_for("key-2") and k != "key-1"
    )
    assert store.get(healthy) == data[healthy]
    broken.recover(sorted(broken.down)[0])
    assert store.get("key-2") == "2"


def test_dataset_processor_matches_in_memory(tmp_path: Path) -> None:
    rng = random.Random(1)
    names = ["plain", "with,comma", 'quote"', "tab\there", "line\nbreak", "é", "it's", ""]
    rows = [(rng.choice(names), rng.randrange(100)) for _ in range(500)]
    source = tmp_path / "in.csv"
    with source.open("w", encoding="utf-8", newline="") as file:
        csv.writer(file).writerows([("name", "amount"), *rows])
    expected: Counter[str] = Counter()
    for name, amount in rows:
        expected[name] += amount
    totals = list(sum_by_key(source, "name", "amount", max_rows_in_memory=20))
    assert len(totals) == len(expected) and dict(totals) == expected
    assert [v for _, v in top_keys(iter(totals), 3)] == sorted(expected.values())[:-4:-1]


def test_dataset_processor_reports_bad_input(tmp_path: Path) -> None:
    source = tmp_path / "in.csv"
    source.write_text("name,amount\na,1\nb,oops\n")
    with pytest.raises(ValueError, match="line 3"):
        list(sum_by_key(source, "name", "amount"))
    with pytest.raises(ValueError, match="missing"):
        list(sum_by_key(source, "name", "nope"))


def test_search_engine() -> None:
    engine = SearchEngine()
    engine.add("raft", "Raft is a consensus algorithm. Consensus needs a majority.")
    engine.add("cache", "A cache trades memory for latency; cache invalidation is hard.")
    engine.add("mix", "The consensus is that cache design matters a great deal in practice")
    assert [name for name, _ in engine.search("consensus")] == ["raft", "mix"]
    assert [name for name, _ in engine.search("cache majority")][-1] == "mix"
    assert {name for name, _ in engine.search("conse* latency")} == {"raft", "cache", "mix"}
    assert len(engine.search("a", limit=1)) == 1
    assert engine.search("absent") == engine.search("") == engine.search("*") == []
    assert engine.phrase("cache design") == {"mix"}
    assert engine.phrase("design cache") == engine.phrase("") == set()


def test_search_engine_update_and_remove() -> None:
    engine = SearchEngine()
    assert engine.search("x") == []
    engine.add("doc", "old words")
    engine.add("doc", "new words")
    assert engine.search("old") == [] and len(engine) == 1
    engine.remove("doc")
    engine.remove("doc")
    engine.add("empty", "")
    assert engine.search("words") == [] and engine._total_length == 0


@pytest.mark.parametrize(
    ("script", "arguments", "expected"),
    [
        ("log-analytics-engine/log_analytics.py", ["data/sample/access.log"], "malformed lines: 1"),
        (
            "service-dependency-analyzer/dependency_analyzer.py",
            ["data/sample/services.json"],
            "wave 1:",
        ),
        ("distributed-cache-simulator/cache_cluster.py", [], "node added"),
    ],
)
def test_command_line(script: str, arguments: list[str], expected: str) -> None:
    path = f"13-enterprise-capstone-labs/{script}"
    result = subprocess.run(
        [sys.executable, "scripts/labs.py", path, *arguments],
        cwd=ROOT,
        capture_output=True,
        text=True,
        check=True,
    )
    assert expected in result.stdout
