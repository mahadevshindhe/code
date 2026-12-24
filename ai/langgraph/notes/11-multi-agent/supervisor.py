"""11 - Supervisor multi-agent: a supervisor LLM picks the next worker agent (or FINISH) using
structured output; workers hand control back via Command(goto="supervisor")."""
import sys
from pathlib import Path
from typing import Literal

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm, is_offline  # noqa: E402

from langchain_core.messages import AIMessage
from pydantic import BaseModel
from langgraph.graph import START, MessagesState, StateGraph
from langgraph.types import Command

WORKERS = ["researcher", "writer"]


class Next(BaseModel):
    next: Literal["researcher", "writer", "FINISH"]


supervisor_llm = get_llm(['{"next": "researcher"}', '{"next": "writer"}', '{"next": "FINISH"}']).with_structured_output(Next)
research_llm = get_llm(["Fact: LangGraph models agents as graphs with persistent state."])
writer_llm = get_llm(["LangGraph lets you build stateful agents as graphs."])


def supervisor(state: MessagesState) -> Command[Literal["researcher", "writer", "__end__"]]:
    decision = supervisor_llm.invoke(
        [("system", f"You manage workers {WORKERS}. Pick who acts next, or FINISH.")] + state["messages"]
    )
    return Command(goto="__end__" if decision.next == "FINISH" else decision.next)


def make_worker(name: str, llm):
    def worker(state: MessagesState) -> Command[Literal["supervisor"]]:
        reply = llm.invoke(state["messages"])
        # Tag the message with the worker name so the supervisor knows who said what.
        return Command(update={"messages": [AIMessage(content=reply.content, name=name)]}, goto="supervisor")
    return worker


builder = StateGraph(MessagesState)
builder.add_node("supervisor", supervisor)
builder.add_node("researcher", make_worker("researcher", research_llm))
builder.add_node("writer", make_worker("writer", writer_llm))
builder.add_edge(START, "supervisor")
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"messages": [("user", "Write one sentence about LangGraph, backed by a fact.")]})
    for m in out["messages"]:
        print(f"[{m.name or m.type}] {m.content}")
    if is_offline():
        assert [m.name for m in out["messages"][1:]] == ["researcher", "writer"]
