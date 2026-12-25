# rollout

Rollout script and threshold configuration.

| File | Purpose |
|---|---|
| `rollout.py` | Raises the weight step by step, compares both versions, rolls back |
| `thresholds.toml` | Steps and limits |
| `test_rollout.py` | Unit tests: `python -m unittest` in this folder |
| `prometheus.yml` | Scraping every 5 seconds |

The script needs traffic. Too few requests or missing metrics never lead to a promotion.

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).
