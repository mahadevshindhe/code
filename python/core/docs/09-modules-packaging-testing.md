# Level 9 – Modules, packaging and testing

Topics 85–94. Lab: [`lab09_modules_testing.py`](../labs/pylabs/lab09_modules_testing.py) with [`tests/conftest.py`](../labs/tests/conftest.py).

---

## 85. How `import` works

`import a.b.c`:

1. Check `sys.modules` (the cache). Modules are imported **once** per process, so a module is a natural singleton (lab test).
2. Otherwise, ask each **finder** on `sys.meta_path` for a **spec**: built-ins, frozen modules, then `PathFinder` searching `sys.path` (script dir, `PYTHONPATH`, the venv's site-packages).
3. The **loader** creates the module, inserts it into `sys.modules` *before* executing it, then runs its code top to bottom.

`sys.path[0]` is the script's directory, so a local file named `json.py` or `random.py` shadows the standard library. Run modules as `python -m package.module` to get consistent import paths.

---

## 86. Packages, namespace packages, relative imports

- A directory with `__init__.py` is a regular package. `__init__.py` runs on first import: keep it light and use it to define the public API.
- Without `__init__.py` it's a **namespace package** (PEP 420), which can span several directories (plugin ecosystems).
- `from . import sibling` and `from ..core import x` work only inside packages, not in scripts run directly.
- `__all__` controls `from m import *` and documents the public API (lab test). A leading underscore marks internal names.

---

## 87. Import-time side effects and circular imports

```python
if __name__ == "__main__":     # run only as a script, not on import (and required for multiprocessing spawn)
    main()
```

- Module top level should define things, not *do* things: no network calls, DB connections or heavy computation at import. That keeps tests, CLIs and workers fast and predictable.
- **Circular imports** (a imports b, b imports a) fail with "partially initialized module". Fixes, in order of preference: move the shared code into a third module; import the module rather than the name (`import a`, then use `a.f` at call time); import inside the function; or use `if TYPE_CHECKING:` for imports needed only for type hints.

---

## 88. Dynamic imports, plugins, module `__getattr__`

```python
importlib.import_module("pkg.mod")
load_object("pkg.mod:factory")               # lab09: the "module:attr" convention (uvicorn, entry points)
pkgutil.iter_modules(package.__path__)       # discover submodules (lab: discover_plugins)
importlib.metadata.entry_points(group="myapp.plugins")   # installed plugins, declared in pyproject
importlib.reload(mod)                        # re-executes in place; old objects keep old classes
```

PEP 562 module-level `__getattr__` and `__dir__` give lazy attributes and deprecation shims (lab: `load_plugin` warns and returns `load_object`). Lazy loading of heavy submodules keeps CLI start-up fast.

---

## 89. Packaging with `pyproject.toml`

```toml
[build-system]
requires = ["hatchling"]
build-backend = "hatchling.build"

[project]
name = "orders-service"
version = "1.4.0"
requires-python = ">=3.12"
dependencies = ["httpx>=0.27", "pydantic>=2.7"]
[project.optional-dependencies]
dev = ["pytest", "mypy", "ruff"]
[project.scripts]
orders = "orders.cli:main"                    # console entry point
```

- Use the **src layout** (`src/orders/…`): tests then run against the installed package, not whatever is in the current directory.
- Build backends include hatchling, setuptools, flit-core, pdm-backend, and maturin (Rust). The frontend is `python -m build` or `uv build`, producing an sdist and a wheel.
- Libraries declare **ranges**. Applications **pin** through a lockfile.

---

## 90. Environments and dependency management

- Use one virtual environment per project (`python -m venv .venv`). Never `pip install` into the system Python.
- **uv** (Rust, from Astral) replaces pip, pip-tools, virtualenv and pyenv with one fast tool: `uv init`, `uv add httpx`, `uv lock`, `uv sync`, `uv run pytest`, `uv python install 3.14`. It's now the common default. Poetry and PDM are mature alternatives.
- The lockfile is committed for applications. A standard lockfile format, `pylock.toml`, was accepted in 2025 (PEP 751).
- Supply chain: pin hashes, use trusted publishing to PyPI, run `pip-audit`, and watch for typo-squatted package names.

---

## 91. pytest fundamentals

```python
@pytest.fixture
def service(client, clock):                     # fixtures depend on fixtures
    return WeatherService(client, clock=clock)

@pytest.mark.parametrize("payload", [{}, {"main": {}}, None], ids=["empty", "no-temp", "null"])
def test_bad_payloads(service, client, payload): ...
```

- Plain `assert`: pytest rewrites asserts to show both values on failure.
- `conftest.py` shares fixtures across a directory without imports (lab: `clock`).
- Fixture scopes are `function` (the default), `class`, `module` and `session`. Use `yield` fixtures for teardown.
- Built-in fixtures: `tmp_path`, `monkeypatch` (`setenv`, `setattr`, `syspath_prepend`), `capsys`, `caplog`, `recwarn`.
- `pytest.raises(E, match=...)`, `pytest.warns`, `pytest.approx`, and `excinfo.group_contains` for exception groups.
- Markers: `skipif`, `xfail`, plus custom markers registered in config. Useful flags: `-k expr`, `-x`, `--lf`, `-n auto` (pytest-xdist).

---

## 92. Test doubles and mocking

```python
client = mock.Mock(spec=["get_json"])        # spec: typos raise AttributeError (lab test)
client.get_json.return_value = {...}
client.get_json.side_effect = ConnectionError            # or a list of successive results
client.get_json.assert_called_once_with(url, {"q": "pune"})
with mock.patch.object(module, "datetime") as fake: ...  # patch where it's LOOKED UP
```

- **Design for testability first**: inject the edges, such as the HTTP client, clock, random source and filesystem. The lab's `WeatherService` takes `client` and `clock`, so tests need no patching at all and run in microseconds.
- Patch the name **in the module that uses it** (`orders.service.datetime`), not where it was defined (`datetime.datetime`).
- Prefer fakes (an in-memory repository, a `FakeClock`) to mocks for anything with behaviour. Assert on outcomes rather than call sequences, or the tests lock in the implementation.
- Use `AsyncMock` for coroutines and `autospec=True` to copy real signatures.

---

## 93. Beyond example tests

- **Property-based testing** with Hypothesis: generate inputs, then assert invariants (`decode(encode(x)) == x`, "sort is idempotent", "simplify preserves value"; the lab's interpreter checks that last one with examples).
- **Coverage**: `pytest --cov=pkg --cov-branch`. Use it to find untested branches, not as a target number.
- **Snapshot/approval tests** for large outputs. **doctest** keeps examples in docstrings honest.
- **Mutation testing** (mutmut) measures whether the tests would catch a bug.
- **Contract/integration tests** against real dependencies in containers (testcontainers-python).

---

## 94. Code-quality toolchain

| Tool | Role |
|---|---|
| **ruff** | linter and formatter (replaces flake8, isort, pyupgrade, black); very fast |
| **mypy** / **pyright** | type checking (Level 6) |
| **pytest** + coverage | tests |
| **pre-commit** | run the above on every commit |
| `pip-audit`, `bandit` | known-vulnerable dependencies, insecure patterns |
| `logging` configured once at the entry point | libraries only call `logging.getLogger(__name__)` and never configure handlers (topic 101) |

---

### Check yourself

1. Why does a file named `random.py` in your project break `import random` elsewhere?
2. Two modules import each other at the top level. Give three ways to break the cycle.
3. Why does `mock.patch("datetime.datetime")` not affect `orders.service`, which did `from datetime import datetime`?
4. Library vs application: who pins exact versions, and why?
