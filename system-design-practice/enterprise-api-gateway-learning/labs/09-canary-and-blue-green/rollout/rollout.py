"""Gradual canary rollout with automatic rollback.

  rollout.py run         go through all steps, exit code 1 after a rollback
  rollout.py set 100     change the weight once (blue-green switch, manual rollout)
"""
import base64
import json
import os
import sys
import time
import tomllib
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass
from pathlib import Path

GATEWAY = os.environ.get("GATEWAY_MANAGEMENT_URL", "http://gateway-service:9000")
PROMETHEUS = os.environ.get("PROMETHEUS_URL", "http://prometheus:9090")
PASSWORD = os.environ.get("RELEASE_PASSWORD", "lab-only")
METRIC = "spring_cloud_gateway_requests_seconds"
TIMEOUT_SECONDS = 5


@dataclass(frozen=True)
class Health:
    requests: float
    error_ratio: float
    p95: float | None


def evaluate(canary: Health | None, stable: Health | None, limits: dict) -> str:
    """Return "ok", "wait" or "rollback". Missing data is never "ok"."""
    if canary is None or stable is None or canary.requests < limits["min_requests_to_judge"]:
        return "wait"
    if canary.error_ratio - stable.error_ratio > limits["max_error_ratio_difference"]:
        return "rollback"
    if canary.p95 is None or stable.p95 is None:
        return "wait"
    if (canary.p95 > stable.p95 * limits["max_p95_ratio"]
            and canary.p95 - stable.p95 > limits["min_p95_difference_seconds"]):
        return "rollback"
    return "ok" if canary.requests >= limits["min_requests"] else "wait"


def query(expression: str) -> float | None:
    url = f"{PROMETHEUS}/api/v1/query?" + urllib.parse.urlencode({"query": expression})
    with urllib.request.urlopen(url, timeout=TIMEOUT_SECONDS) as response:
        result = json.load(response)["data"]["result"]
    value = float(result[0]["value"][1]) if result else None
    return None if value is None or value != value else value  # NaN: no traffic


def health(route: str, window_seconds: int) -> Health | None:
    selector = f'routeId="{route}"'
    window = f"[{window_seconds}s]"
    try:
        requests = query(f"sum(increase({METRIC}_count{{{selector}}}{window}))")
        if not requests:
            return None
        # No 5xx series exists until the first error, so an empty result means zero here.
        errors = query(f'sum(increase({METRIC}_count{{{selector},httpStatusCode=~"5.."}}{window}))') or 0.0
        p95 = query(f"histogram_quantile(0.95, sum by (le) (rate({METRIC}_bucket{{{selector}}}{window})))")
    except (OSError, ValueError, KeyError) as error:
        print(f"  no metrics: {error}", flush=True)
        return None
    return Health(requests, errors / requests, p95)


def set_weight(weight: int) -> None:
    credentials = base64.b64encode(f"release-manager:{PASSWORD}".encode()).decode()
    request = urllib.request.Request(
        f"{GATEWAY}/actuator/canary", method="POST", data=json.dumps({"weight": weight}).encode(),
        headers={"Content-Type": "application/json", "Authorization": f"Basic {credentials}"})
    with urllib.request.urlopen(request, timeout=TIMEOUT_SECONDS):
        print(f"canary weight: {weight}%", flush=True)


def observe(limits: dict, baseline: Health | None) -> tuple[bool, Health | None]:
    """Watch one step. Returns whether to continue, and the latest values of the stable version."""
    start = time.monotonic()
    while True:
        time.sleep(limits["poll_seconds"])
        elapsed = time.monotonic() - start
        # Never look back past the start of the step, but keep enough scrapes for rate().
        window = int(min(max(elapsed, 60), limits["observation_seconds"]))
        canary = health("pricing-canary", window)
        # At 100% the stable version has no traffic, so its last known values are the baseline.
        baseline = health("pricing-stable", window) or baseline
        verdict = evaluate(canary, baseline, limits)
        print(f"  {elapsed:4.0f}s {verdict}: canary={canary} stable={baseline}", flush=True)
        if verdict == "rollback":
            return False, baseline
        if verdict == "ok" and elapsed >= limits["observation_seconds"]:
            return True, baseline
        if elapsed >= limits["max_step_seconds"]:
            print("  no clear result within the time limit", flush=True)
            return False, baseline


def run(limits: dict) -> int:
    baseline = None
    try:
        for step in limits["steps"]:
            set_weight(step)
            healthy, baseline = observe(limits, baseline)
            if not healthy:
                set_weight(0)
                print("ROLLED BACK", flush=True)
                return 1
    except BaseException:
        # Includes Ctrl+C: an unobserved canary must not keep its traffic.
        set_weight(0)
        raise
    print("PROMOTED", flush=True)
    return 0


def main(arguments: list[str]) -> int:
    if arguments == ["run"]:
        return run(tomllib.loads(Path(__file__).with_name("thresholds.toml").read_text(encoding="utf-8")))
    if len(arguments) == 2 and arguments[0] == "set" and arguments[1].isdigit():
        set_weight(int(arguments[1]))
        return 0
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
