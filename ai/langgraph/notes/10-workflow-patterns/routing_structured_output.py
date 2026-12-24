"""10 - Routing: an LLM classifies the input with structured output, then a specialist node runs."""
import sys
from pathlib import Path
from typing import Literal, TypedDict

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm, is_offline  # noqa: E402

from pydantic import BaseModel, Field
from langgraph.graph import END, START, StateGraph


class Route(BaseModel):
    step: Literal["billing", "technical", "general"] = Field(description="Which team should handle it")


llm = get_llm([
    '{"step": "technical"}',                      # router answer (JSON of Route)
    "Try clearing your cache and restarting.",    # specialist answer
])
router_llm = llm.with_structured_output(Route)


class State(TypedDict):
    question: str
    route: str
    answer: str


def classify(state: State) -> dict:
    return {"route": router_llm.invoke(f"Classify this support request: {state['question']}").step}


def make_specialist(team: str):
    def specialist(state: State) -> dict:
        return {"answer": llm.invoke(f"As the {team} team, answer: {state['question']}").content}
    return specialist


builder = StateGraph(State)
builder.add_node("classify", classify)
for team in ("billing", "technical", "general"):
    builder.add_node(team, make_specialist(team))
    builder.add_edge(team, END)
builder.add_edge(START, "classify")
builder.add_conditional_edges("classify", lambda s: s["route"], ["billing", "technical", "general"])
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"question": "The app crashes on start"})
    print(out)
    if is_offline():
        assert out["route"] == "technical" and "cache" in out["answer"]
