"""Make the numbered lab folders importable, and run a lab file as a script.

Names such as ``06-trees-and-hierarchies`` are not valid package names, so every topic folder
goes on ``sys.path`` and module names are kept unique across the repository.

    python scripts/labs.py 07-graph-algorithms/shortest-path/shortest_paths.py
"""

import runpy
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def add_to_path() -> None:
    """Append (never prepend, so nothing shadows the stdlib) each topic folder to ``sys.path``."""
    for folder in sorted(ROOT.glob("[0-9][0-9]-*/*/")):
        if str(folder) not in sys.path:
            sys.path.append(str(folder))


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit("usage: python scripts/labs.py <lab-file.py> [args...]")
    add_to_path()
    sys.argv = sys.argv[1:]
    runpy.run_path(sys.argv[0], run_name="__main__")
