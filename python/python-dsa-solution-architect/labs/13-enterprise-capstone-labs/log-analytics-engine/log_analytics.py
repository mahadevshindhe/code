"""Streaming analytics over access logs.

    python scripts/labs.py 13-enterprise-capstone-labs/log-analytics-engine/log_analytics.py \
        data/sample/access.log
"""

import heapq
import math
import re
import sys
from collections import Counter, defaultdict
from collections.abc import Iterable
from dataclasses import dataclass, field
from datetime import datetime
from pathlib import Path

_LINE = re.compile(
    r"(?P<time>\S+) (?P<method>[A-Z]+) (?P<path>\S+) (?P<status>\d{3}) (?P<ms>\d+(?:\.\d+)?)"
)


@dataclass(frozen=True, slots=True)
class Record:
    time: datetime
    endpoint: str
    status: int
    latency_ms: float


def parse(line: str) -> Record | None:
    """Parse ``<ISO time> <METHOD> <path> <status> <ms>``; None when malformed."""
    match = _LINE.fullmatch(line.strip())
    if match is None:
        return None
    try:
        time = datetime.fromisoformat(match["time"])
    except ValueError:
        return None
    path = match["path"].split("?", 1)[0]
    return Record(time, f"{match['method']} {path}", int(match["status"]), float(match["ms"]))


class LatencyHistogram:
    """Percentiles within about 2.5% from logarithmic buckets, in bounded memory.

    Averaging the p95 of several servers is wrong; adding their histograms is right.
    """

    _GROWTH = 1.05

    def __init__(self) -> None:
        self._buckets: Counter[int] = Counter()
        self.count = 0

    def add(self, value: float) -> None:
        self._buckets[math.ceil(math.log(max(value, 0.001), self._GROWTH))] += 1
        self.count += 1

    def merge(self, other: "LatencyHistogram") -> None:
        self._buckets.update(other._buckets)
        self.count += other.count

    def percentile(self, p: float) -> float:
        if not self.count or not 0 < p <= 100:
            raise ValueError("need data and 0 < p <= 100")
        remaining = math.ceil(p / 100 * self.count)
        for bucket in sorted(self._buckets):
            remaining -= self._buckets[bucket]
            if remaining <= 0:
                break
        return float(self._GROWTH ** (bucket - 0.5))  # geometric middle of the bucket


@dataclass
class LogAnalytics:
    """One pass, with memory proportional to distinct endpoints and minutes, not lines."""

    malformed: int = 0
    requests: Counter[str] = field(default_factory=Counter)
    errors: Counter[str] = field(default_factory=Counter)
    per_minute: Counter[datetime] = field(default_factory=Counter)
    latency: defaultdict[str, LatencyHistogram] = field(
        default_factory=lambda: defaultdict(LatencyHistogram)
    )

    def ingest(self, lines: Iterable[str]) -> None:
        for line in lines:
            if not line.strip():
                continue
            record = parse(line)
            if record is None:
                self.malformed += 1
                continue
            self.requests[record.endpoint] += 1
            self.errors[record.endpoint] += record.status >= 500
            self.per_minute[record.time.replace(second=0, microsecond=0)] += 1
            self.latency[record.endpoint].add(record.latency_ms)

    def top_endpoints(self, k: int) -> list[tuple[str, int]]:
        """Busiest endpoints, ties by name. O(u log k) with a bounded heap."""
        return heapq.nsmallest(k, self.requests.items(), key=lambda item: (-item[1], item[0]))

    def error_rate(self, endpoint: str) -> float:
        requests = self.requests[endpoint]
        return self.errors[endpoint] / requests if requests else 0.0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("usage: log_analytics.py <access.log>")
    analytics = LogAnalytics()
    with Path(sys.argv[1]).open(encoding="utf-8") as log:
        analytics.ingest(log)
    print(f"{'endpoint':28} {'requests':>8} {'errors':>7} {'p50 ms':>8} {'p95 ms':>8}")
    for name, total in analytics.top_endpoints(10):
        histogram = analytics.latency[name]
        print(
            f"{name:28} {total:>8} {analytics.error_rate(name):>7.1%}"
            f" {histogram.percentile(50):>8.1f} {histogram.percentile(95):>8.1f}"
        )
    print(f"malformed lines: {analytics.malformed}")
