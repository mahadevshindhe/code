"""02 - Reducers decide HOW a node's update merges into state.

Default: last write wins (overwrite). Annotated[type, reducer]: reducer(old, new) -> merged.
"""
import operator
from typing import Annotated, TypedDict

from langchain_core.messages import AIMessage, HumanMessage, RemoveMessage
from langgraph.graph import END, START, MessagesState, StateGraph
from langgraph.graph.message import add_messages


def keep_max(old: int, new: int) -> int:  # any (old, new) -> value function is a reducer
    return max(old, new)


class State(TypedDict):
    status: str                                   # overwrite
    log: Annotated[list[str], operator.add]       # append (list concat)
    total: Annotated[int, operator.add]           # sum
    best: Annotated[int, keep_max]                # custom


def step_a(state: State) -> dict:
    return {"status": "a", "log": ["a ran"], "total": 5, "best": 7}


def step_b(state: State) -> dict:
    return {"status": "b", "log": ["b ran"], "total": 10, "best": 3}


builder = StateGraph(State)
builder.add_node("a", step_a)
builder.add_node("b", step_b)
builder.add_edge(START, "a")
builder.add_edge("a", "b")
builder.add_edge("b", END)
graph = builder.compile()


# --- add_messages: the reducer behind MessagesState --------------------------------
def chat_node(state: MessagesState) -> dict:
    return {"messages": [AIMessage(content="hi there", id="ai-1")]}


def edit_node(state: MessagesState) -> dict:
    # Same id => replace in place. RemoveMessage(id) => delete.
    return {"messages": [AIMessage(content="hi there (edited)", id="ai-1"), RemoveMessage(id="h-0")]}


chat = StateGraph(MessagesState)
chat.add_node("chat", chat_node)
chat.add_node("edit", edit_node)
chat.add_edge(START, "chat")
chat.add_edge("chat", "edit")
chat_graph = chat.compile()

if __name__ == "__main__":
    out = graph.invoke({"status": "init", "log": ["start"], "total": 1, "best": 0})
    print(out)
    assert out == {"status": "b", "log": ["start", "a ran", "b ran"], "total": 16, "best": 7}

    msgs = chat_graph.invoke({"messages": [HumanMessage(content="hello", id="h-0")]})["messages"]
    print([(type(m).__name__, m.content) for m in msgs])
    assert [m.content for m in msgs] == ["hi there (edited)"]

    # add_messages also accepts plain tuples/dicts and converts them.
    merged = add_messages([], [("user", "x")])
    assert isinstance(merged[0], HumanMessage)
