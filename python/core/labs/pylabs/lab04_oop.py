"""Lab 04 - Classes, descriptors and metaprogramming (docs Level 4, topics 31-42)."""
from __future__ import annotations

import enum
import functools
from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any, ClassVar, Protocol, runtime_checkable


# --- descriptors -----------------------------------------------------------
class Validated:
    """Data descriptor base: __set_name__ learns the attribute name, so no name is repeated."""

    def __set_name__(self, owner, name: str) -> None:
        self.public_name = name
        self.private_name = "_" + name

    def __get__(self, obj, objtype=None):
        if obj is None:
            return self   # accessed on the class: return the descriptor itself
        return getattr(obj, self.private_name)

    def __set__(self, obj, value) -> None:
        self.validate(value)
        setattr(obj, self.private_name, value)

    def validate(self, value) -> None:
        raise NotImplementedError


class Positive(Validated):
    def validate(self, value) -> None:
        if not isinstance(value, (int, float)) or value <= 0:
            raise ValueError(f"{self.public_name} must be a positive number, got {value!r}")


class NonBlank(Validated):
    def validate(self, value) -> None:
        if not isinstance(value, str) or not value.strip():
            raise ValueError(f"{self.public_name} must be a non-blank string")


class Product:
    name = NonBlank()
    price = Positive()
    quantity = Positive()

    def __init__(self, name: str, price: float, quantity: int) -> None:
        self.name, self.price, self.quantity = name, price, quantity   # goes through __set__

    @property
    def total(self) -> float:
        return self.price * self.quantity

    @functools.cached_property
    def expensive_report(self) -> str:
        # non-data descriptor: first access stores the result in instance __dict__, which then wins
        self.report_calls = getattr(self, "report_calls", 0) + 1
        return f"{self.name}: {self.total:.2f}"


class Temperature:
    """property with a setter and computed attribute."""

    def __init__(self, celsius: float) -> None:
        self.celsius = celsius

    @property
    def celsius(self) -> float:
        return self._celsius

    @celsius.setter
    def celsius(self, value: float) -> None:
        if value < -273.15:
            raise ValueError("below absolute zero")
        self._celsius = value

    @property
    def fahrenheit(self) -> float:
        return self._celsius * 9 / 5 + 32

    @classmethod
    def from_fahrenheit(cls, f: float) -> Temperature:
        return cls((f - 32) * 5 / 9)   # cls, not Temperature: subclasses get instances of themselves

    @staticmethod
    def is_freezing(celsius: float) -> bool:
        return celsius <= 0


# --- cooperative multiple inheritance -------------------------------------
class Base:
    def __init__(self, **kwargs) -> None:
        self.trace = ["Base"]
        super().__init__(**kwargs)    # object.__init__ takes no kwargs: every class must consume its own


class Loggable(Base):
    def __init__(self, *, log_level: str = "INFO", **kwargs) -> None:
        super().__init__(**kwargs)
        self.log_level = log_level
        self.trace.append("Loggable")


class Cacheable(Base):
    def __init__(self, *, ttl: int = 60, **kwargs) -> None:
        super().__init__(**kwargs)
        self.ttl = ttl
        self.trace.append("Cacheable")


class Service(Loggable, Cacheable):
    def __init__(self, name: str, **kwargs) -> None:
        super().__init__(**kwargs)
        self.name = name
        self.trace.append("Service")


# --- registration hooks ----------------------------------------------------
class Plugin:
    """__init_subclass__: a registry without a metaclass."""

    registry: ClassVar[dict[str, type[Plugin]]] = {}

    def __init_subclass__(cls, *, name: str | None = None, **kwargs) -> None:
        super().__init_subclass__(**kwargs)
        key = name or cls.__name__.lower()
        if key in Plugin.registry:
            raise TypeError(f"duplicate plugin {key!r}")
        Plugin.registry[key] = cls

    @classmethod
    def create(cls, key: str, *args, **kwargs) -> Plugin:
        return cls.registry[key](*args, **kwargs)


class SingletonMeta(type):
    """Metaclass: controls what calling the class does. Usually a module-level instance is simpler."""

    _instances: dict[type, Any] = {}

    def __call__(cls, *args, **kwargs):
        if cls not in SingletonMeta._instances:
            SingletonMeta._instances[cls] = super().__call__(*args, **kwargs)
        return SingletonMeta._instances[cls]


class AppConfig(metaclass=SingletonMeta):
    def __init__(self, env: str = "dev") -> None:
        self.env = env


class FieldsMeta(type):
    """Metaclass that collects annotated fields at class-creation time (what dataclass does with a decorator)."""

    def __new__(mcs, name, bases, namespace):
        cls = super().__new__(mcs, name, bases, namespace)
        cls._fields = tuple(namespace.get("__annotations__", {}))
        return cls


class Record(metaclass=FieldsMeta):
    def __init__(self, *values) -> None:
        if len(values) != len(self._fields):
            raise TypeError(f"expected {len(self._fields)} values")
        for f, v in zip(self._fields, values):
            setattr(self, f, v)


# --- ABCs and Protocols ----------------------------------------------------
class Shape(ABC):
    @abstractmethod
    def area(self) -> float: ...

    def describe(self) -> str:      # template method using the abstract hook
        return f"{type(self).__name__} with area {self.area():.2f}"


class Square(Shape):
    def __init__(self, side: float) -> None:
        self.side = side

    def area(self) -> float:
        return self.side ** 2


@runtime_checkable
class SupportsClose(Protocol):
    def close(self) -> None: ...


class Connection:   # never inherits SupportsClose: structural typing
    def __init__(self) -> None:
        self.closed = False

    def close(self) -> None:
        self.closed = True


def close_all(things: list[SupportsClose]) -> int:
    for t in things:
        t.close()
    return len(things)


# --- dataclasses and enums -------------------------------------------------
@dataclass(frozen=True, order=True, slots=True)
class Version:
    major: int
    minor: int = 0
    patch: int = 0

    @classmethod
    def parse(cls, text: str) -> Version:
        return cls(*map(int, text.split(".")))

    def __str__(self) -> str:
        return f"{self.major}.{self.minor}.{self.patch}"


@dataclass
class Order:
    id: int
    items: list[str] = field(default_factory=list)   # a shared [] default is rejected by dataclass
    discount: float = 0.0
    internal_note: str = field(default="", repr=False, compare=False)

    def __post_init__(self) -> None:
        if not 0 <= self.discount <= 1:
            raise ValueError("discount must be between 0 and 1")


class Status(enum.StrEnum):
    PENDING = enum.auto()
    SHIPPED = enum.auto()
    DELIVERED = enum.auto()

    def can_move_to(self, other: Status) -> bool:
        order = list(Status)
        return order.index(other) == order.index(self) + 1


class Permission(enum.Flag):
    READ = enum.auto()
    WRITE = enum.auto()
    EXECUTE = enum.auto()
    ALL = READ | WRITE | EXECUTE


class LazyProxy:
    """__getattr__ runs only when normal lookup fails: handy for delegation and lazy loading."""

    def __init__(self, factory) -> None:
        self._factory = factory
        self._target = None

    def __getattr__(self, name):
        if self._target is None:
            self._target = self._factory()
        return getattr(self._target, name)
