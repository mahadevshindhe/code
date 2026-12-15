"""Lab 09 - Modules, the import system, and code designed for testing (docs Level 9, topics 85-94)."""
from __future__ import annotations

import importlib
import logging
import pkgutil
import warnings
from dataclasses import dataclass
from datetime import datetime, timezone
from types import ModuleType
from typing import Callable, Protocol

__all__ = ["load_object", "discover_plugins", "WeatherService", "Forecast"]

log = logging.getLogger(__name__)   # module-level logger named after the module: configure in the app, not here


# --- dynamic imports -------------------------------------------------------
def load_object(spec: str) -> object:
    """Load "package.module:attr.sub" like entry points and WSGI/ASGI servers do."""
    module_name, _, attr_path = spec.partition(":")
    if not module_name or not attr_path:
        raise ValueError(f"expected 'module:attr', got {spec!r}")
    obj: object = importlib.import_module(module_name)
    for part in attr_path.split("."):
        obj = getattr(obj, part)
    return obj


def discover_plugins(package: ModuleType) -> dict[str, ModuleType]:
    """Import every submodule of a package that defines `register` (namespace-package friendly)."""
    found = {}
    for info in pkgutil.iter_modules(package.__path__, package.__name__ + "."):
        module = importlib.import_module(info.name)
        if callable(getattr(module, "register", None)):
            found[info.name.rsplit(".", 1)[-1]] = module
    return found


def __getattr__(name: str):
    """PEP 562 module __getattr__: deprecate a renamed attribute without breaking importers."""
    if name == "load_plugin":
        warnings.warn("load_plugin is deprecated; use load_object", DeprecationWarning, stacklevel=2)
        return load_object
    raise AttributeError(f"module {__name__!r} has no attribute {name!r}")


# --- testable design: inject the edges (HTTP, clock) ----------------------
class HttpClient(Protocol):
    def get_json(self, url: str, params: dict) -> dict: ...


@dataclass(frozen=True)
class Forecast:
    city: str
    temp_c: float
    fetched_at: datetime

    @property
    def is_hot(self) -> bool:
        return self.temp_c >= 30


class WeatherService:
    BASE = "https://api.example.test/weather"

    def __init__(self, client: HttpClient, clock: Callable[[], datetime] | None = None,
                 cache_seconds: int = 600) -> None:
        self._client = client
        self._clock = clock or (lambda: datetime.now(timezone.utc))
        self._cache_seconds = cache_seconds
        self._cache: dict[str, Forecast] = {}

    def forecast(self, city: str) -> Forecast:
        city = city.strip().lower()
        if not city:
            raise ValueError("city is required")
        now = self._clock()
        cached = self._cache.get(city)
        if cached and (now - cached.fetched_at).total_seconds() < self._cache_seconds:
            return cached
        try:
            data = self._client.get_json(self.BASE, {"q": city})
            temp = float(data["main"]["temp"])
        except (KeyError, TypeError, ValueError) as e:
            raise RuntimeError(f"bad response for {city}") from e
        except ConnectionError:
            if cached:
                log.warning("weather API down, serving stale forecast for %s", city)
                return cached
            raise
        result = Forecast(city, temp, now)
        self._cache[city] = result
        return result


def slugify(text: str) -> str:
    import re
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")
