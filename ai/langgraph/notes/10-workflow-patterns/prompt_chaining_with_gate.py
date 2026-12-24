"""10 - Prompt chaining: each LLM call consumes the previous output; a code gate can stop early."""
import sys
from pathlib import Path
from typing import TypedDict

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm, is_offline  # noqa: E402

from langgraph.graph import END, START, StateGraph

llm = get_llm([
    "Mondays: coffee, bugs, and a meeting that could have been an email.",
    "Mondays: coffee, bugs, and a meeting that could have been an email. At least the build is green!",
])


class State(TypedDict):
    topic: str
    joke: str
    improved: str


def generate(state: State) -> dict:
    return {"joke": llm.invoke(f"Write a short joke about {state['topic']}").content}


def gate(state: State) -> str:
    # Plain-code check between LLM steps: cheap, deterministic quality control.
    return "improve" if len(state["joke"]) > 20 else END


def improve(state: State) -> dict:
    return {"improved": llm.invoke(f"Add a twist to this joke: {state['joke']}").content}


builder = StateGraph(State)
builder.add_node(generate)
builder.add_node(improve)
builder.add_edge(START, "generate")
builder.add_conditional_edges("generate", gate, ["improve", END])
builder.add_edge("improve", END)
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"topic": "Mondays"})
    print(out)
    if is_offline():
        assert out["improved"].endswith("green!")
