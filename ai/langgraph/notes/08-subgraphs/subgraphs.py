"""08 - Subgraphs: reuse a compiled graph as a node.

A) Shared keys  -> add the compiled subgraph directly as a node.
B) Different schema -> call the subgraph inside a node and map state in/out.
"""
import operator
from typing import Annotated, TypedDict

from langgraph.graph import END, START, StateGraph


# ---- A) subgraph shares the "text" key with the parent ---------------------------
# Pitfall: if the shared key had an operator.add reducer in BOTH graphs, the subgraph
# returns the whole accumulated list and the parent appends it again -> duplicates.
class SubState(TypedDict):
    text: str
    sub_private: str  # parent never sees this


def sub_step(state: SubState) -> dict:
    return {"text": state["text"].upper(), "sub_private": "hidden"}


sub_graph = StateGraph(SubState).add_node(sub_step).add_edge(START, "sub_step").compile()


class ParentState(TypedDict):
    log: Annotated[list[str], operator.add]
    text: str
    question: str
    answer: str


def parent_start(state: ParentState) -> dict:
    return {"log": ["parent start"], "text": "draft"}


# ---- B) subgraph with a totally different schema ---------------------------------
class ResearchState(TypedDict):
    query: str
    findings: str


def research(state: ResearchState) -> dict:
    return {"findings": f"facts about {state['query']}"}


research_graph = StateGraph(ResearchState).add_node(research).add_edge(START, "research").compile()


def call_research(state: ParentState) -> dict:
    result = research_graph.invoke({"query": state["question"]})  # map parent -> child
    return {"answer": result["findings"], "log": ["research done"]}  # map child -> parent


builder = StateGraph(ParentState)
builder.add_node("parent_start", parent_start)
builder.add_node("shared_sub", sub_graph)        # A
builder.add_node("call_research", call_research)  # B
builder.add_edge(START, "parent_start")
builder.add_edge("parent_start", "shared_sub")
builder.add_edge("shared_sub", "call_research")
builder.add_edge("call_research", END)
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"question": "rivers", "log": []})
    print(out)
    assert out["log"] == ["parent start", "research done"] and out["text"] == "DRAFT"
    assert out["answer"] == "facts about rivers" and "sub_private" not in out

    # subgraphs=True streams events from inside subgraphs; namespace says where they came from.
    for ns, update in graph.stream({"question": "x", "log": []}, stream_mode="updates", subgraphs=True):
        print(ns or "(root)", update)

    print(graph.get_graph(xray=True).draw_mermaid())  # xray=True expands subgraphs in the diagram
