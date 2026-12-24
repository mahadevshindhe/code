"""Runs every example script; each one asserts its own expected output.

Run from notes/:  pytest -q
Without OPENAI_API_KEY the LLM examples use the scripted fake model, so this is offline and deterministic.
"""
import subprocess
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
EXAMPLES = sorted(
    p for p in ROOT.glob("[0-9][0-9]-*/*.py") if not p.name.startswith("test_")
)


@pytest.mark.parametrize("script", EXAMPLES, ids=lambda p: f"{p.parent.name}/{p.name}")
def test_example_runs(script: Path):
    r = subprocess.run([sys.executable, str(script)], capture_output=True, text=True, cwd=ROOT, timeout=120)
    assert r.returncode == 0, r.stdout[-2000:] + r.stderr[-4000:]
