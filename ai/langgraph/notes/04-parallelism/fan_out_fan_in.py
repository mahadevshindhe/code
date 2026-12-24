"""04 - Static parallelism: one node fans out to several, which join before the next step.

Nodes in the same "superstep" run concurrently. Parallel writes to the same key
NEED a reducer, otherwise LangGraph raises InvalidUpdateError.
"""
import operator
from typing import Annotated, TypedDict

from langgraph.graph import END, START, StateGraph


class State(TypedDict):
    topic: str
    sources: Annotated[list[str], operator.add]  # reducer merges parallel writes
    report: str


def fetch_web(state: State) -> dict:
    return {"sources": [f"web:{state['topic']}"]}


def fetch_docs(state: State) -> dict:
    return {"sources": [f"docs:{state['topic']}"]}


def fetch_db(state: State) -> dict:
    return {"sources": [f"db:{state['topic']}"]}


def aggregate(state: State) -> dict:
    return {"report": " | ".join(sorted(state["sources"]))}


builder = StateGraph(State)
for fn in (fetch_web, fetch_docs, fetch_db, aggregate):
    builder.add_node(fn)
for name in ("fetch_web", "fetch_docs", "fetch_db"):
    builder.add_edge(START, name)      # fan-out
builder.add_edge(["fetch_web", "fetch_docs", "fetch_db"], "aggregate")  # fan-in: waits for ALL
builder.add_edge("aggregate", END)
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"topic": "ai"})
    print(out["report"])
    assert out["report"] == "db:ai | docs:ai | web:ai"
