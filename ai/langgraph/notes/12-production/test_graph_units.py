"""12 - Testing graphs with pytest: test nodes as plain functions, test routing, test the whole
graph, and test a graph starting mid-way by seeding state with update_state(as_node=...).

Run: pytest 12-production/test_graph_units.py -q
"""
import importlib.util
from pathlib import Path

from langgraph.checkpoint.memory import InMemorySaver

ROOT = Path(__file__).resolve().parents[1]


def load(rel: str):
    spec = importlib.util.spec_from_file_location(Path(rel).stem, ROOT / rel)  # folders have dashes, so load by path
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


cond = load("03-control-flow/conditional_edges.py")


def test_node_is_a_plain_function():
    assert cond.classify({"number": 4}) == {"kind": "even"}


def test_router():
    assert cond.should_continue({"number": 1}) == "__end__"
    assert cond.should_continue({"number": 5}) == "classify"


def test_whole_graph():
    assert cond.graph.invoke({"number": 3, "attempts": 0})["number"] == 1


def test_partial_execution_from_a_node():
    # Recompile with a checkpointer, pretend "classify" just ran, and execute only what follows.
    graph = cond.builder.compile(checkpointer=InMemorySaver(), interrupt_after=["count"])
    cfg = {"configurable": {"thread_id": "t"}}
    graph.update_state(cfg, {"number": 8, "kind": "even", "attempts": 0}, as_node="classify")
    out = graph.invoke(None, cfg)  # runs "even" then "count", stops at the breakpoint
    assert out["number"] == 4 and out["attempts"] == 1
