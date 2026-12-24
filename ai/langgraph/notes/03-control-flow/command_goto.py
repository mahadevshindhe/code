"""03 - Command: update state AND choose the next node from inside a node (no separate router)."""
from typing import Literal, TypedDict

from langgraph.errors import GraphRecursionError
from langgraph.graph import START, StateGraph
from langgraph.types import Command


class State(TypedDict):
    amount: int
    decision: str


# The return annotation Command[Literal[...]] tells LangGraph the possible targets (for drawing).
def review(state: State) -> Command[Literal["approve", "reject"]]:
    if state["amount"] <= 1000:
        return Command(update={"decision": "auto"}, goto="approve")
    return Command(update={"decision": "manual"}, goto="reject")


def approve(state: State) -> dict:
    return {"decision": state["decision"] + "-approved"}


def reject(state: State) -> dict:
    return {"decision": state["decision"] + "-rejected"}


builder = StateGraph(State)
builder.add_node(review)
builder.add_node(approve)
builder.add_node(reject)
builder.add_edge(START, "review")
graph = builder.compile()


# --- recursion_limit guards runaway loops -----------------------------------------
class Loop(TypedDict):
    n: int


def forever(state: Loop) -> Command[Literal["forever"]]:
    return Command(update={"n": state["n"] + 1}, goto="forever")


loop_graph = StateGraph(Loop).add_node(forever).add_edge(START, "forever").compile()

if __name__ == "__main__":
    assert graph.invoke({"amount": 500})["decision"] == "auto-approved"
    assert graph.invoke({"amount": 5000})["decision"] == "manual-rejected"
    print("command routing ok")

    try:
        loop_graph.invoke({"n": 0}, {"recursion_limit": 5})
        raise AssertionError("expected GraphRecursionError")
    except GraphRecursionError:
        print("recursion limit stopped the loop")
