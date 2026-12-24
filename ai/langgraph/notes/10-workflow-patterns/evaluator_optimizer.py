"""10 - Evaluator-optimizer: generator drafts, evaluator grades with feedback, loop until pass or max tries."""
import sys
from pathlib import Path
from typing import Literal, TypedDict

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm, is_offline  # noqa: E402

from pydantic import BaseModel, Field
from langgraph.graph import END, START, StateGraph

MAX_ATTEMPTS = 3


class Grade(BaseModel):
    verdict: Literal["pass", "fail"]
    feedback: str = Field(description="How to improve if failed")


generator = get_llm(["Roses are red.", "Roses are red, graphs are blue, edges connect nodes, and so do you."])
evaluator = get_llm([
    '{"verdict": "fail", "feedback": "Too short, make it a full rhyme about graphs."}',
    '{"verdict": "pass", "feedback": ""}',
]).with_structured_output(Grade)


class State(TypedDict):
    task: str
    draft: str
    feedback: str
    verdict: str
    attempts: int


def generate(state: State) -> dict:
    prompt = state["task"] + (f"\nFix this: {state['feedback']}" if state.get("feedback") else "")
    return {"draft": generator.invoke(prompt).content, "attempts": state.get("attempts", 0) + 1}


def evaluate(state: State) -> dict:
    g = evaluator.invoke(f"Grade this poem for the task '{state['task']}':\n{state['draft']}")
    return {"verdict": g.verdict, "feedback": g.feedback}


def route(state: State) -> Literal["generate", "__end__"]:
    if state["verdict"] == "pass" or state["attempts"] >= MAX_ATTEMPTS:  # always bound the loop
        return END
    return "generate"


builder = StateGraph(State)
builder.add_node(generate)
builder.add_node(evaluate)
builder.add_edge(START, "generate")
builder.add_edge("generate", "evaluate")
builder.add_conditional_edges("evaluate", route)
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"task": "Write a poem about graphs"})
    print(out)
    if is_offline():
        assert out["verdict"] == "pass" and out["attempts"] == 2
