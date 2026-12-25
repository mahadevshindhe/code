"""Check that the interpreter and the packages in requirements.txt are usable."""

import sys
from importlib.util import find_spec

REQUIRED = ("pytest", "pytest_cov", "ruff", "mypy", "memory_profiler")


def problems() -> list[str]:
    """Return one human-readable message per setup problem; empty means ready."""
    found = [f"missing package: {name}" for name in REQUIRED if find_spec(name) is None]
    if sys.version_info < (3, 11):  # noqa: UP036 - the point is to report an old interpreter
        found.insert(0, f"Python 3.11+ required, found {sys.version.split()[0]}")
    return found


if __name__ == "__main__":
    issues = problems()
    print("\n".join(issues) or "Environment ready")
    sys.exit(bool(issues))
