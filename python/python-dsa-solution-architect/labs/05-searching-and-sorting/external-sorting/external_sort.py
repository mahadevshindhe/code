"""Sort text files larger than memory: sorted runs on disk, then a k-way merge."""

import heapq
from collections.abc import Callable, Iterable, Iterator
from pathlib import Path
from tempfile import TemporaryDirectory
from typing import Any

from generator_pipeline import chunked


def _read(path: Path) -> Iterator[str]:
    with path.open(encoding="utf-8", newline="\n") as file:
        for line in file:
            yield line.rstrip("\n")


def _write(path: Path, lines: Iterable[str]) -> None:
    with path.open("w", encoding="utf-8", newline="\n") as file:
        file.writelines(f"{line}\n" for line in lines)


def external_sort(
    source: Path,
    target: Path,
    *,
    key: Callable[[str], Any] | None = None,
    max_lines_in_memory: int = 100_000,
    fan_in: int = 64,
) -> None:
    """Stable sort of the lines of ``source`` into ``target``.

    O(n log n) CPU, O(max_lines_in_memory) memory, and every line is read and written once per
    pass. ``fan_in`` caps open files; more runs than that cost extra merge passes. ``target``
    is replaced only after the sort succeeds.
    """
    if fan_in < 2:
        raise ValueError("fan_in must be at least 2")
    with TemporaryDirectory(dir=target.parent) as workspace:
        folder = Path(workspace)
        runs: list[Path] = []
        for i, chunk in enumerate(chunked(_read(source), max_lines_in_memory)):
            runs.append(folder / f"run-0-{i}")
            _write(runs[-1], sorted(chunk, key=key))
        level = 0
        while len(runs) > 1:
            level += 1
            merged: list[Path] = []
            for i, group in enumerate(chunked(runs, fan_in)):
                merged.append(folder / f"run-{level}-{i}")
                _write(merged[-1], heapq.merge(*map(_read, group), key=key))
                for run in group:
                    run.unlink()
            runs = merged
        if not runs:
            runs = [folder / "empty"]
            _write(runs[0], [])
        runs[0].replace(target)
