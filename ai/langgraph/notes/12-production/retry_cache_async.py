"""12 - Reliability features: RetryPolicy, CachePolicy, async nodes, durability modes."""
import asyncio
from typing import TypedDict

from langgraph.cache.memory import InMemoryCache
from langgraph.checkpoint.memory import InMemorySaver
from langgraph.graph import START, StateGraph
from langgraph.types import CachePolicy, RetryPolicy

calls = {"flaky": 0, "expensive": 0}


class State(TypedDict):
    x: int
    y: int
    z: int


def flaky(state: State) -> dict:
    calls["flaky"] += 1
    if calls["flaky"] < 3:
        raise ConnectionError("transient network error")  # retried by RetryPolicy
    return {"y": state["x"] + 1}


def expensive(state: State) -> dict:
    calls["expensive"] += 1
    return {"z": state["y"] * 100}


builder = StateGraph(State)
builder.add_node(
    "flaky", flaky,
    retry_policy=RetryPolicy(max_attempts=3, initial_interval=0.01, retry_on=ConnectionError),
)
builder.add_node("expensive", expensive, cache_policy=CachePolicy(ttl=60))  # same input -> cached
builder.add_edge(START, "flaky")
builder.add_edge("flaky", "expensive")
graph = builder.compile(cache=InMemoryCache())


# --- async: define nodes with async def and use ainvoke/astream -------------------
class AState(TypedDict):
    urls: list[str]
    pages: list[str]


async def fetch_all(state: AState) -> dict:
    async def fetch(u: str) -> str:
        await asyncio.sleep(0.01)  # stand-in for an HTTP call
        return f"<html>{u}</html>"
    return {"pages": await asyncio.gather(*(fetch(u) for u in state["urls"]))}


async_graph = (
    StateGraph(AState).add_node(fetch_all).add_edge(START, "fetch_all").compile(checkpointer=InMemorySaver())
)

if __name__ == "__main__":
    assert graph.invoke({"x": 1}) == {"x": 1, "y": 2, "z": 200}
    assert calls["flaky"] == 3, "failed twice, succeeded on the 3rd attempt"

    calls["flaky"] = 10  # make flaky succeed immediately from now on
    graph.invoke({"x": 1})
    assert calls["expensive"] == 1, "second run hit the node cache"
    print("retry + cache ok:", calls)

    out = asyncio.run(async_graph.ainvoke(
        {"urls": ["a", "b"]},
        {"configurable": {"thread_id": "1"}},
        durability="sync",  # "exit" (fastest) | "async" (default) | "sync" (safest): when checkpoints are written
    ))
    print(out["pages"])
    assert out["pages"] == ["<html>a</html>", "<html>b</html>"]
