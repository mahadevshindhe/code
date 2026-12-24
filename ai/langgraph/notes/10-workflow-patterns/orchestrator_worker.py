"""10 - Orchestrator-worker: an LLM plans sections at runtime, Send spawns one worker per section."""
import operator
import sys
from pathlib import Path
from typing import Annotated, TypedDict

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm, is_offline  # noqa: E402

from pydantic import BaseModel
from langgraph.graph import END, START, StateGraph
from langgraph.types import Send


class Section(BaseModel):
    name: str
    description: str


class Plan(BaseModel):
    sections: list[Section]


planner_llm = get_llm([
    '{"sections": [{"name": "Intro", "description": "what LangGraph is"},'
    ' {"name": "State", "description": "reducers"}, {"name": "Agents", "description": "tool loops"}]}'
]).with_structured_output(Plan)
writer_llm = get_llm(["## Section\nGenerated text."])


class State(TypedDict):
    topic: str
    sections: list[Section]
    completed: Annotated[list[str], operator.add]  # workers append here in parallel
    report: str


class WorkerState(TypedDict):
    section: Section


def orchestrator(state: State) -> dict:
    return {"sections": planner_llm.invoke(f"Plan a report on {state['topic']}").sections}


def assign_workers(state: State) -> list[Send]:
    return [Send("worker", {"section": s}) for s in state["sections"]]


def worker(state: WorkerState) -> dict:
    s = state["section"]
    body = writer_llm.invoke(f"Write section '{s.name}': {s.description}").content
    return {"completed": [f"# {s.name}\n{body}"]}


def synthesizer(state: State) -> dict:
    return {"report": "\n\n---\n\n".join(state["completed"])}


builder = StateGraph(State)
builder.add_node(orchestrator)
builder.add_node("worker", worker)
builder.add_node(synthesizer)
builder.add_edge(START, "orchestrator")
builder.add_conditional_edges("orchestrator", assign_workers, ["worker"])
builder.add_edge("worker", "synthesizer")
builder.add_edge("synthesizer", END)
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"topic": "LangGraph"})
    print(out["report"])
    if is_offline():
        assert len(out["completed"]) == 3 and out["report"].count("---") == 2
