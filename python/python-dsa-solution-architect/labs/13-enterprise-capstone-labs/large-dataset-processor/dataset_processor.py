"""Aggregate CSV files larger than memory.

    python scripts/generate_data.py sales 200000
    python scripts/labs.py \
        13-enterprise-capstone-labs/large-dataset-processor/dataset_processor.py \
        data/generated/sales.csv region amount
"""

import csv
import heapq
import sys
from ast import literal_eval
from collections.abc import Iterator
from itertools import groupby
from pathlib import Path
from tempfile import TemporaryDirectory

from external_sort import external_sort


def _pairs(source: Path, key_column: str, value_column: str) -> Iterator[tuple[str, float]]:
    with source.open(encoding="utf-8", newline="") as file:
        reader = csv.DictReader(file)
        missing = {key_column, value_column} - set(reader.fieldnames or ())
        if missing:
            raise ValueError(f"missing columns: {sorted(missing)}")
        for row in reader:
            try:
                yield row[key_column], float(row[value_column])
            except (TypeError, ValueError) as error:
                raise ValueError(f"{source}, line {reader.line_num}: {error}") from error


def sum_by_key(
    source: Path, key_column: str, value_column: str, max_rows_in_memory: int = 100_000
) -> Iterator[tuple[str, float]]:
    """Yield ``(key, total)`` in key order using sort-based aggregation.

    Memory stays bounded even if every key is distinct, where a hash aggregate would not.
    Databases make the same switch when a GROUP BY spills to disk.
    """
    with TemporaryDirectory() as workspace:
        projected, ordered = Path(workspace) / "projected", Path(workspace) / "ordered"
        with projected.open("w", encoding="utf-8", newline="\n") as file:
            for key, value in _pairs(source, key_column, value_column):
                # repr escapes newlines and tabs, so one record is always exactly one line
                file.write(f"{key!r}\t{value!r}\n")
        external_sort(
            projected,
            ordered,
            key=lambda line: line.split("\t", 1)[0],
            max_lines_in_memory=max_rows_in_memory,
        )
        with ordered.open(encoding="utf-8", newline="\n") as file:
            split = (line.rstrip("\n").split("\t", 1) for line in file)
            for key, group in groupby(split, key=lambda pair: pair[0]):
                yield _unquote(key), sum(float(value) for _, value in group)


def _unquote(text: str) -> str:
    return str(literal_eval(text))


def top_keys(totals: Iterator[tuple[str, float]], k: int) -> list[tuple[str, float]]:
    """Largest totals first, holding only ``k`` entries."""
    return heapq.nlargest(k, totals, key=lambda item: item[1])


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("usage: dataset_processor.py <file.csv> <key column> <value column>")
    for name, total in top_keys(sum_by_key(Path(sys.argv[1]), sys.argv[2], sys.argv[3]), 10):
        print(f"{name:20} {total:>16,.2f}")
