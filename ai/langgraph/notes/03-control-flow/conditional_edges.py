"""03 - Branching with add_conditional_edges and looping until a condition holds."""
from typing import Literal, TypedDict

from langgraph.graph import END, START, StateGraph


class State(TypedDict):
    number: int
    kind: str
    attempts: int


def classify(state: State) -> dict:
    return {"kind": "even" if state["number"] % 2 == 0 else "odd"}


def handle_even(state: State) -> dict:
    return {"number": state["number"] // 2}


def handle_odd(state: State) -> dict:
    return {"number": state["number"] * 3 + 1}


def count(state: State) -> dict:
    return {"attempts": state.get("attempts", 0) + 1}


# Routing function: reads state, returns the NAME of the next node (or END).
def route_kind(state: State) -> Literal["even", "odd"]:
    return state["kind"]


def should_continue(state: State) -> Literal["classify", "__end__"]:
    return END if state["number"] == 1 else "classify"


builder = StateGraph(State)
builder.add_node("classify", classify)
builder.add_node("even", handle_even)
builder.add_node("odd", handle_odd)
builder.add_node("count", count)
builder.add_edge(START, "classify")
builder.add_conditional_edges("classify", route_kind)   # return value == node name
builder.add_edge("even", "count")
builder.add_edge("odd", "count")
builder.add_conditional_edges("count", should_continue)  # loop back or stop
graph = builder.compile()

# Alternative: path_map translates router labels to node names
#   builder.add_conditional_edges("classify", route_kind, {"even": "even", "odd": "odd"})

if __name__ == "__main__":
    out = graph.invoke({"number": 6, "attempts": 0})  # Collatz: 6,3,10,5,16,8,4,2,1
    print(out)
    assert out["number"] == 1 and out["attempts"] == 8
