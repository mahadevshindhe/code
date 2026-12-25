# Running the labs

Run everything from the repository root.

| Goal | Command |
|---|---|
| Check the setup | `python 00-getting-started/python-basics/check_environment.py` |
| All tests | `python -m pytest` |
| One level | `python -m pytest tests/unit/test_07_graphs.py -v` |
| Run a lab or benchmark | `python scripts/labs.py 12-performance-engineering/benchmarking/bench_structures.py` |
| Coverage | `python -m pytest --cov=. --cov-report=term-missing` |
| Lint and types | `python -m ruff check .` and `python -m mypy .` |

`scripts/labs.py` puts each topic folder on `sys.path`, which is how a capstone can write
`from hash_ring import HashRing`. See `docs/design-decisions/001-flat-modules.md`.
