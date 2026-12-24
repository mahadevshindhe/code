"""04 - Dynamic parallelism with Send: the number of workers is decided at runtime (map-reduce)."""
import operator
from typing import Annotated, TypedDict

from langgraph.graph import END, START, StateGraph
from langgraph.types import Send


class OverallState(TypedDict):
    documents: list[str]
    summaries: Annotated[list[str], operator.add]
    final: str


class WorkerState(TypedDict):  # each worker gets its OWN private input, not the whole state
    doc: str


def fan_out(state: OverallState) -> list[Send]:
    # One Send per item -> one parallel "summarize" task each.
    return [Send("summarize", {"doc": d}) for d in state["documents"]]


def summarize(state: WorkerState) -> dict:
    return {"summaries": [state["doc"][:5]]}  # writes back into OverallState via reducer


def reduce(state: OverallState) -> dict:
    return {"final": ",".join(sorted(state["summaries"]))}


builder = StateGraph(OverallState)
builder.add_node("summarize", summarize)
builder.add_node("reduce", reduce)
builder.add_conditional_edges(START, fan_out, ["summarize"])
builder.add_edge("summarize", "reduce")
builder.add_edge("reduce", END)
graph = builder.compile()

if __name__ == "__main__":
    docs = ["alpha document", "bravo document", "charlie document", "delta document"]
    out = graph.invoke({"documents": docs})
    print(out["final"])
    assert out["final"] == "alpha,bravo,charl,delta"
