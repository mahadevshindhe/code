"""06 - Static breakpoints (interrupt_before) for debugging, plus editing state while paused."""
from typing import TypedDict

from langgraph.checkpoint.memory import InMemorySaver
from langgraph.graph import START, StateGraph


class State(TypedDict):
    draft: str
    sent: str


def write(state: State) -> dict:
    return {"draft": "Dear team, teh release is ready."}


def send(state: State) -> dict:
    return {"sent": state["draft"]}


graph = (
    StateGraph(State)
    .add_sequence([write, send])
    .add_edge(START, "write")
    .compile(checkpointer=InMemorySaver(), interrupt_before=["send"])
)

if __name__ == "__main__":
    cfg = {"configurable": {"thread_id": "1"}}
    graph.invoke({"draft": ""}, cfg)
    snap = graph.get_state(cfg)
    print("paused before:", snap.next, "| draft:", snap.values["draft"])

    graph.update_state(cfg, {"draft": snap.values["draft"].replace("teh", "the")})  # fix it
    out = graph.invoke(None, cfg)  # None input = continue from the checkpoint
    print(out["sent"])
    assert out["sent"] == "Dear team, the release is ready."
