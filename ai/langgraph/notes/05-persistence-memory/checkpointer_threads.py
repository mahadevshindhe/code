"""05 - Short-term memory: a checkpointer saves state after every superstep, per thread_id.

Also shows get_state, get_state_history (time travel) and update_state (forking).
"""
import operator
from typing import Annotated, TypedDict

from langgraph.checkpoint.memory import InMemorySaver
from langgraph.graph import END, START, StateGraph


class State(TypedDict):
    turns: Annotated[list[str], operator.add]


def remember(state: State) -> dict:
    return {"turns": [f"bot saw {len(state['turns'])} turn(s)"]}


builder = StateGraph(State)
builder.add_node(remember)
builder.add_edge(START, "remember")
builder.add_edge("remember", END)
# shortcut: InMemorySaver is lost on restart; use SqliteSaver / PostgresSaver in production (see 12-production).
graph = builder.compile(checkpointer=InMemorySaver())

if __name__ == "__main__":
    alice = {"configurable": {"thread_id": "alice"}}
    bob = {"configurable": {"thread_id": "bob"}}

    graph.invoke({"turns": ["hi"]}, alice)
    out = graph.invoke({"turns": ["again"]}, alice)       # continues alice's thread
    print("alice:", out["turns"])
    assert out["turns"] == ["hi", "bot saw 1 turn(s)", "again", "bot saw 3 turn(s)"]

    assert graph.invoke({"turns": ["yo"]}, bob)["turns"] == ["yo", "bot saw 1 turn(s)"]  # isolated

    # Current snapshot of a thread
    snap = graph.get_state(alice)
    print("next:", snap.next, "| values:", snap.values)

    # Time travel: history is newest-first; every superstep is a checkpoint.
    history = list(graph.get_state_history(alice))
    for h in history:
        print(h.config["configurable"]["checkpoint_id"][:8], h.metadata["step"], h.next, h.values)

    # Fork from the checkpoint taken right after the first run finished (step 1, nothing next).
    first_done = next(h for h in reversed(history) if h.metadata["step"] == 1)
    fork_cfg = graph.update_state(first_done.config, {"turns": ["edited past"]})
    forked = graph.invoke({"turns": ["branch"]}, fork_cfg)
    print("forked:", forked["turns"])
    assert forked["turns"] == ["hi", "bot saw 1 turn(s)", "edited past", "branch", "bot saw 4 turn(s)"]
