"""Lab 01 - The data model (docs Level 1, topics 1-10).

A Vector that plugs into Python's protocols through special methods, and an
immutable, hashable Money value object with __slots__.
"""
from __future__ import annotations

import math
import reprlib
from decimal import Decimal
from numbers import Real
from typing import Iterator


class Vector:
    """An n-dimensional vector. Immutable by convention, so it can be hashable."""

    __slots__ = ("_components",)

    def __init__(self, components) -> None:
        self._components = tuple(float(c) for c in components)

    # --- representation -------------------------------------------------
    def __repr__(self) -> str:
        # reprlib keeps huge vectors from flooding logs: Vector([0.0, 1.0, 2.0, 3.0, 4.0, ...])
        body = reprlib.repr(list(self._components))
        return f"{type(self).__name__}({body})"

    def __str__(self) -> str:
        return str(self._components)

    # --- container / sequence protocol ----------------------------------
    def __len__(self) -> int:
        return len(self._components)

    def __iter__(self) -> Iterator[float]:
        return iter(self._components)

    def __getitem__(self, key):
        if isinstance(key, slice):
            return type(self)(self._components[key])   # slicing returns a Vector, not a tuple
        return self._components[key]

    # --- equality and hashing -------------------------------------------
    def __eq__(self, other: object) -> bool:
        if not isinstance(other, Vector):
            return NotImplemented   # let the other operand try; == then falls back to identity
        return self._components == other._components

    def __hash__(self) -> int:
        return hash(self._components)   # equal objects must have equal hashes

    # --- numeric protocol -----------------------------------------------
    def __abs__(self) -> float:
        return math.hypot(*self._components)

    def __bool__(self) -> bool:
        return any(self._components)

    def __add__(self, other):
        if not isinstance(other, Vector):
            return NotImplemented
        if len(self) != len(other):
            raise ValueError("vectors must have the same dimension")
        return Vector(a + b for a, b in zip(self, other))

    def __mul__(self, scalar):
        if not isinstance(scalar, Real):
            return NotImplemented
        return Vector(c * scalar for c in self)

    __rmul__ = __mul__   # 3 * v  -> int.__mul__ returns NotImplemented -> Vector.__rmul__

    def __matmul__(self, other):
        if not isinstance(other, Vector):
            return NotImplemented
        return sum(a * b for a, b in zip(self, other, strict=True))

    def __neg__(self) -> Vector:
        return Vector(-c for c in self)

    def __format__(self, spec: str) -> str:
        return "(" + ", ".join(format(c, spec) for c in self) + ")"


class Money:
    """Immutable value object: equality by value, hashable, no per-instance __dict__."""

    __slots__ = ("amount", "currency")

    def __init__(self, amount: Decimal | str | int, currency: str) -> None:
        # Decimal, never float, for money: 0.1 + 0.2 != 0.3 in binary floating point
        object.__setattr__(self, "amount", Decimal(amount))
        object.__setattr__(self, "currency", currency.upper())

    def __setattr__(self, name, value):
        raise AttributeError(f"{type(self).__name__} is immutable")

    def __delattr__(self, name):
        raise AttributeError(f"{type(self).__name__} is immutable")

    def __reduce__(self):
        # copy/deepcopy/pickle rebuild slotted objects with setattr, which we forbid: rebuild via __init__
        return (type(self), (str(self.amount), self.currency))

    def __repr__(self) -> str:
        return f"Money({str(self.amount)!r}, {self.currency!r})"

    def __eq__(self, other: object) -> bool:
        if not isinstance(other, Money):
            return NotImplemented
        return (self.amount, self.currency) == (other.amount, other.currency)

    def __hash__(self) -> int:
        return hash((self.amount, self.currency))

    def __add__(self, other: Money) -> Money:
        if not isinstance(other, Money):
            return NotImplemented
        if other.currency != self.currency:
            raise ValueError(f"cannot add {self.currency} and {other.currency}")
        return Money(self.amount + other.amount, self.currency)

    def __lt__(self, other: Money) -> bool:
        if not isinstance(other, Money) or other.currency != self.currency:
            return NotImplemented
        return self.amount < other.amount


class Deck:
    """Only __len__ and __getitem__: Python derives iteration, `in`, reversed() and random.choice support."""

    ranks = [str(n) for n in range(2, 11)] + list("JQKA")
    suits = ["spades", "diamonds", "clubs", "hearts"]

    def __init__(self) -> None:
        self._cards = [(rank, suit) for suit in self.suits for rank in self.ranks]

    def __len__(self) -> int:
        return len(self._cards)

    def __getitem__(self, position):
        return self._cards[position]
