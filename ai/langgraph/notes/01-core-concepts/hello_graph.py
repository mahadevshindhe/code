"""01 - The smallest useful LangGraph: State + Nodes + Edges + compile + invoke."""
from typing import TypedDict

from langgraph.graph import END, START, StateGraph


# 1. State: the shared data every node reads from and writes to.
class State(TypedDict):
    name: str
    greeting: str
    shout: str


# 2. Nodes: plain functions. Take the state, return a PARTIAL update (only changed keys).
def greet(state: State) -> dict:
    return {"greeting": f"Hello, {state['name']}!"}


def shout(state: State) -> dict:
    return {"shout": state["greeting"].upper()}


# 3. Graph: register nodes, wire edges, compile.
builder = StateGraph(State)
builder.add_node("greet", greet)
builder.add_node("shout", shout)
builder.add_edge(START, "greet")
builder.add_edge("greet", "shout")
builder.add_edge("shout", END)
graph = builder.compile()

if __name__ == "__main__":
    result = graph.invoke({"name": "Ada"})
    print(result)
    assert result == {"name": "Ada", "greeting": "Hello, Ada!", "shout": "HELLO, ADA!"}

    # Built-in diagram of the compiled graph (paste into any Mermaid renderer).
    print(graph.get_graph().draw_mermaid())
