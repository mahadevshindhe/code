"""07 - Streaming: values, updates, custom, messages, debug; multiple modes at once."""
import sys
from pathlib import Path
from typing import TypedDict

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm  # noqa: E402

from langgraph.config import get_stream_writer
from langgraph.graph import START, StateGraph


class State(TypedDict):
    topic: str
    joke: str
    rating: str


llm = get_llm(["Why did the graph cross the road? To reach the END node."])


def tell_joke(state: State) -> dict:
    writer = get_stream_writer()
    writer({"progress": "calling LLM"})  # emitted on stream_mode="custom"
    msg = llm.invoke(f"Tell a one-line joke about {state['topic']}")
    return {"joke": msg.content}


def rate(state: State) -> dict:
    return {"rating": "5/5"}


graph = StateGraph(State).add_sequence([tell_joke, rate]).add_edge(START, "tell_joke").compile()

if __name__ == "__main__":
    inp = {"topic": "graphs"}

    print("-- updates: only what each node returned")
    updates = list(graph.stream(inp, stream_mode="updates"))
    for u in updates:
        print(u)
    assert [list(u) for u in updates] == [["tell_joke"], ["rate"]]

    print("-- values: full state after each step")
    values = list(graph.stream(inp, stream_mode="values"))
    assert values[-1]["rating"] == "5/5"

    print("-- multiple modes: (mode, chunk) tuples")
    seen = set()
    for mode, chunk in graph.stream(inp, stream_mode=["custom", "messages", "updates"]):
        seen.add(mode)
        if mode == "messages":
            token, meta = chunk  # LLM tokens + which node produced them
            print("token:", repr(token.content), "from", meta["langgraph_node"])
        else:
            print(mode, chunk)
    assert {"custom", "messages", "updates"} <= seen
