"""Why arrays grow geometrically: aggregate analysis of append."""


def copies_for_appends(n: int, *, factor: float = 1.0, increment: int = 0) -> int:
    """Count elements copied by ``n`` appends when capacity becomes ``cap * factor + increment``.

    Geometric growth copies O(n) in total, so O(1) amortized per append. A fixed increment
    copies O(n^2 / increment), so O(n) per append.
    """
    if factor < 1 or (factor == 1 and increment < 1):
        raise ValueError("capacity must grow")
    capacity, copied = 1, 0
    for size in range(n):
        if size == capacity:
            copied += size
            capacity = max(capacity + 1, int(capacity * factor) + increment)
    return copied


if __name__ == "__main__":
    for n in (1_000, 10_000, 100_000):
        doubling = copies_for_appends(n, factor=2)
        fixed = copies_for_appends(n, increment=100)
        print(f"n={n:>7,}  copies/append: doubling {doubling / n:.2f}, +100 {fixed / n:.1f}")
