"""Solutions to the level 3 exercises (problem statements are in the level README)."""

import operator
from collections.abc import Callable, Sequence

_PAIRS = {")": "(", "]": "[", "}": "{"}
_OPERATORS: dict[str, Callable[[float, float], float]] = {
    "+": operator.add,
    "-": operator.sub,
    "*": operator.mul,
    "/": operator.truediv,
}


def is_balanced(text: str) -> bool:
    """Check bracket nesting, ignoring other characters. O(n)."""
    stack: list[str] = []
    for char in text:
        if char in _PAIRS.values():
            stack.append(char)
        elif char in _PAIRS and (not stack or stack.pop() != _PAIRS[char]):
            return False
    return not stack


def evaluate_rpn(tokens: Sequence[str]) -> float:
    """Evaluate reverse Polish notation. O(n). Raises ValueError when malformed."""
    stack: list[float] = []
    for token in tokens:
        if token in _OPERATORS:
            if len(stack) < 2:
                raise ValueError(f"operator {token!r} needs two operands")
            right, left = stack.pop(), stack.pop()
            stack.append(_OPERATORS[token](left, right))
        else:
            stack.append(float(token))
    if len(stack) != 1:
        raise ValueError("expression must reduce to one value")
    return stack[0]


def days_until_warmer(temperatures: Sequence[float]) -> list[int]:
    """Monotonic stack: days until a higher reading, 0 if none. O(n)."""
    result = [0] * len(temperatures)
    waiting: list[int] = []
    for day, temperature in enumerate(temperatures):
        while waiting and temperatures[waiting[-1]] < temperature:
            earlier = waiting.pop()
            result[earlier] = day - earlier
        waiting.append(day)
    return result
