"""Backtracking: depth-first search over partial solutions, pruned as early as possible."""

from collections.abc import Iterator, Sequence


def combinations_to_target(candidates: Sequence[int], target: int) -> list[list[int]]:
    """Every multiset of positive candidates adding to ``target``. Exponential worst case."""
    ordered = sorted(set(candidates))
    if ordered and ordered[0] <= 0:
        raise ValueError("candidates must be positive")
    result: list[list[int]] = []

    def extend(start: int, remaining: int, chosen: list[int]) -> None:
        if remaining == 0:
            result.append(chosen[:])
            return
        for i in range(start, len(ordered)):
            if ordered[i] > remaining:
                break  # sorted, so every later candidate is too large as well
            chosen.append(ordered[i])
            extend(i, remaining - ordered[i], chosen)
            chosen.pop()

    extend(0, target, [])
    return result


def n_queens(n: int) -> Iterator[tuple[int, ...]]:
    """Yield placements as the queen's column for each row. O(n!) worst case."""
    columns: list[int] = []
    used: set[tuple[str, int]] = set()

    def place(row: int) -> Iterator[tuple[int, ...]]:
        if row == n:
            yield tuple(columns)
            return
        for column in range(n):
            lines = {("col", column), ("down", row - column), ("up", row + column)}
            if used.isdisjoint(lines):
                used.update(lines)
                columns.append(column)
                yield from place(row + 1)
                columns.pop()
                used.difference_update(lines)

    return place(0)


def solve_sudoku(board: Sequence[Sequence[int]]) -> list[list[int]] | None:
    """Solve a 9x9 board (0 = empty), always filling the most constrained cell first."""
    grid = [list(row) for row in board]

    def options(r: int, c: int) -> set[int]:
        top, left = r - r % 3, c - c % 3
        box = {grid[i][j] for i in range(top, top + 3) for j in range(left, left + 3)}
        return set(range(1, 10)) - set(grid[r]) - {row[c] for row in grid} - box

    def fill() -> bool:
        empty = [(r, c) for r in range(9) for c in range(9) if grid[r][c] == 0]
        if not empty:
            return True
        r, c = min(empty, key=lambda cell: len(options(*cell)))
        for digit in options(r, c):
            grid[r][c] = digit
            if fill():
                return True
        grid[r][c] = 0
        return False

    return grid if fill() else None
