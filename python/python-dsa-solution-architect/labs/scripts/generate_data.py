"""Generate reproducible synthetic data in data/generated (ignored by git).

python scripts/generate_data.py {logs,sales} <rows>
"""

import argparse
import random
from collections.abc import Iterator
from datetime import UTC, datetime, timedelta

from labs import ROOT

ENDPOINTS = ("GET /orders", "POST /orders", "GET /products", "GET /customers", "POST /payments")
REGIONS = ("apac", "emea", "latam", "na")


def logs(rows: int, rng: random.Random) -> Iterator[str]:
    """Log-normal latency, as real services show, with 2% server errors."""
    now = datetime(2025, 1, 1, tzinfo=UTC)
    for _ in range(rows):
        now += timedelta(seconds=rng.expovariate(2))
        endpoint = rng.choices(ENDPOINTS, weights=(40, 15, 30, 10, 5))[0]
        status = 500 if rng.random() < 0.02 else 200
        yield f"{now.isoformat()} {endpoint} {status} {rng.lognormvariate(3.5, 0.6):.1f}"


def sales(rows: int, rng: random.Random) -> Iterator[str]:
    yield "order_id,region,amount"
    for order in range(rows):
        yield f"{order},{rng.choice(REGIONS)},{rng.uniform(5, 500):.2f}"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Generate synthetic lab data.")
    parser.add_argument("kind", choices=("logs", "sales"))
    parser.add_argument("rows", type=int)
    options = parser.parse_args()
    name, generate = {"logs": ("access.log", logs), "sales": ("sales.csv", sales)}[options.kind]
    target = ROOT / "data" / "generated" / name
    with target.open("w", encoding="utf-8", newline="\n") as file:
        file.writelines(f"{line}\n" for line in generate(options.rows, random.Random(0)))
    print(f"wrote {target}")
