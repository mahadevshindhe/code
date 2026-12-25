"""Solve divide-and-conquer recurrences T(n) = a T(n/b) + Theta(n^d log^k n)."""

import math


def _term(power: float, log_power: int) -> str:
    parts = []
    if not math.isclose(power, 0, abs_tol=1e-9):
        parts.append("n" if math.isclose(power, 1) else f"n^{power:.4g}")
    if log_power:
        parts.append("log n" if log_power == 1 else f"log^{log_power} n")
    return " ".join(parts) or "1"


def solve(a: float, b: float, d: float, k: int = 0) -> str:
    """Return the tight bound.

    Compares the work at the leaves, n^log_b(a), with the work at the root, n^d log^k n.

    Args:
        a: Number of subproblems (>= 1).
        b: Factor by which the input shrinks (> 1).
        d: Polynomial exponent of the divide/combine cost (>= 0).
        k: Log exponent of the divide/combine cost (>= 0).
    """
    if a < 1 or b <= 1 or d < 0 or k < 0:
        raise ValueError("requires a >= 1, b > 1, d >= 0, k >= 0")
    leaves = math.log(a, b)
    if math.isclose(leaves, d, abs_tol=1e-9):
        return f"Theta({_term(d, k + 1)})"
    if leaves > d:
        return f"Theta({_term(leaves, 0)})"
    return f"Theta({_term(d, k)})"


if __name__ == "__main__":
    for label, args in {
        "binary search": (1, 2, 0),
        "merge sort": (2, 2, 1),
        "Karatsuba": (3, 2, 1),
        "Strassen": (7, 2, 2),
    }.items():
        print(f"{label:14} {solve(*args)}")
