"""05 - Long-term memory: a Store shares data ACROSS threads (e.g. user preferences).

Checkpointer = per-thread conversation state. Store = namespaced key/value memory for any thread.
"""
from typing import TypedDict

from langgraph.checkpoint.memory import InMemorySaver
from langgraph.config import get_store
from langgraph.graph import START, StateGraph
from langgraph.store.memory import InMemoryStore


class State(TypedDict):
    user_id: str
    message: str
    reply: str


def chat(state: State) -> dict:
    store = get_store()  # the store passed to compile(), available inside any node
    ns = ("users", state["user_id"], "prefs")
    if state["message"].startswith("call me "):
        store.put(ns, "name", {"value": state["message"][len("call me "):]})
        return {"reply": "noted"}
    item = store.get(ns, "name")
    return {"reply": f"hello {item.value['value'] if item else 'stranger'}"}


store = InMemoryStore()  # production: PostgresStore (supports semantic search via index=...)
graph = (
    StateGraph(State)
    .add_node(chat)
    .add_edge(START, "chat")
    .compile(checkpointer=InMemorySaver(), store=store)
)

if __name__ == "__main__":
    graph.invoke({"user_id": "u1", "message": "call me Ada"}, {"configurable": {"thread_id": "t1"}})
    # A brand-new thread still remembers, because the store is cross-thread.
    out = graph.invoke({"user_id": "u1", "message": "hi"}, {"configurable": {"thread_id": "t2"}})
    print(out["reply"])
    assert out["reply"] == "hello Ada"
    assert graph.invoke({"user_id": "u2", "message": "hi"}, {"configurable": {"thread_id": "t3"}})["reply"] == "hello stranger"
    print(store.search(("users", "u1")))
