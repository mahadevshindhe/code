"""01 - add_sequence shortcut, runtime config, input/output schemas."""
from typing import TypedDict

from langchain_core.runnables import RunnableConfig
from langgraph.graph import START, StateGraph


class InputState(TypedDict):
    text: str


class OutputState(TypedDict):
    result: str


class State(InputState, OutputState):  # internal state = input keys + output keys + private keys
    words: list[str]


def split(state: State) -> dict:
    return {"words": state["text"].split()}


def join(state: State, config: RunnableConfig) -> dict:
    # Per-run settings arrive via config["configurable"], not via state.
    sep = config["configurable"].get("separator", " ")
    return {"result": sep.join(reversed(state["words"]))}


builder = StateGraph(State, input_schema=InputState, output_schema=OutputState)
builder.add_sequence([split, join])  # nodes named after the functions, chained in order
builder.add_edge(START, "split")
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"text": "graphs are fun"}, config={"configurable": {"separator": "-"}})
    print(out)
    assert out == {"result": "fun-are-graphs"}  # "words" is private: not in the output schema
