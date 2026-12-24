"""06 - Human-in-the-loop with interrupt() + Command(resume=...).

interrupt() pauses the graph, saves state via the checkpointer and surfaces a payload.
Resuming RE-RUNS the interrupted node from its start; interrupt() then returns the resume value.
"""
from typing import Literal, TypedDict

from langgraph.checkpoint.memory import InMemorySaver
from langgraph.graph import END, START, StateGraph
from langgraph.types import Command, interrupt


class State(TypedDict):
    action: str
    status: str


def propose(state: State) -> dict:
    return {"action": f"DELETE {state['action']}"}


def human_review(state: State) -> Command[Literal["execute", "cancel"]]:
    # Keep code before interrupt() idempotent: it runs again on resume.
    answer = interrupt({"question": "Approve this action?", "action": state["action"]})
    if answer.get("approved"):
        return Command(update={"action": answer.get("edited", state["action"])}, goto="execute")
    return Command(goto="cancel")


def execute(state: State) -> dict:
    return {"status": f"executed: {state['action']}"}


def cancel(state: State) -> dict:
    return {"status": "cancelled"}


builder = StateGraph(State)
for fn in (propose, human_review, execute, cancel):
    builder.add_node(fn)
builder.add_edge(START, "propose")
builder.add_edge("propose", "human_review")
builder.add_edge("execute", END)
builder.add_edge("cancel", END)
graph = builder.compile(checkpointer=InMemorySaver())  # interrupts REQUIRE a checkpointer

if __name__ == "__main__":
    cfg = {"configurable": {"thread_id": "review-1"}}
    paused = graph.invoke({"action": "/tmp/cache"}, cfg)
    payload = paused["__interrupt__"][0].value
    print("paused with:", payload)
    assert graph.get_state(cfg).next == ("human_review",)

    # Human approves but edits the action.
    done = graph.invoke(Command(resume={"approved": True, "edited": "DELETE /tmp/cache/old"}), cfg)
    print(done["status"])
    assert done["status"] == "executed: DELETE /tmp/cache/old"

    cfg2 = {"configurable": {"thread_id": "review-2"}}
    graph.invoke({"action": "/etc"}, cfg2)
    assert graph.invoke(Command(resume={"approved": False}), cfg2)["status"] == "cancelled"
    print("rejection path ok")
