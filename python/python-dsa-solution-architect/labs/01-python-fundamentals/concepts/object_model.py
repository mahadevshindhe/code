"""Python's object model: value objects, descriptors and class registration."""

from dataclasses import dataclass
from decimal import Decimal
from typing import Any, ClassVar


@dataclass(frozen=True, slots=True)
class Money:
    """Immutable value object: hashable, compared by value, no per-instance ``__dict__``."""

    amount: Decimal
    currency: str

    def __add__(self, other: "Money") -> "Money":
        self._require_same_currency(other)
        return Money(self.amount + other.amount, self.currency)

    def __lt__(self, other: "Money") -> bool:
        self._require_same_currency(other)
        return self.amount < other.amount

    def _require_same_currency(self, other: "Money") -> None:
        if self.currency != other.currency:
            raise ValueError(f"currency mismatch: {self.currency} and {other.currency}")


class Positive:
    """Data descriptor that rejects non-positive numbers on every assignment."""

    def __set_name__(self, owner: type, name: str) -> None:
        self._name = f"_{name}"

    def __get__(self, instance: Any, owner: type) -> float:
        value: float = getattr(instance, self._name)
        return value

    def __set__(self, instance: Any, value: float) -> None:
        if value <= 0:
            raise ValueError(f"{self._name[1:]} must be positive, got {value}")
        setattr(instance, self._name, value)


class PoolSettings:
    """Example owner of ``Positive`` fields."""

    size = Positive()
    timeout = Positive()

    def __init__(self, size: float, timeout: float) -> None:
        self.size = size
        self.timeout = timeout


class Exporter:
    """Plugin base: subclasses register themselves by ``format`` when they are defined."""

    registry: ClassVar[dict[str, type["Exporter"]]] = {}

    def __init_subclass__(cls, *, format: str, **kwargs: Any) -> None:
        super().__init_subclass__(**kwargs)
        if format in Exporter.registry:
            raise ValueError(f"exporter already registered for {format!r}")
        Exporter.registry[format] = cls

    def export(self, row: dict[str, Any]) -> str:
        raise NotImplementedError


class CsvExporter(Exporter, format="csv"):
    def export(self, row: dict[str, Any]) -> str:
        return ",".join(str(value) for value in row.values())
