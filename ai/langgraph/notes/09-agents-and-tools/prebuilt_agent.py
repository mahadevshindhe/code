"""09 - The same agent in one call with the prebuilt create_react_agent, plus a tool that
reads graph state and a tool that asks a human (interrupt inside a tool)."""
import sys
from pathlib import Path
from typing import Annotated

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm, is_offline  # noqa: E402

from langchain_core.messages import AIMessage
from langchain_core.tools import tool
from langgraph.checkpoint.memory import InMemorySaver
from langgraph.prebuilt import InjectedState, create_react_agent
from langgraph.types import Command, interrupt


@tool
def count_messages(state: Annotated[dict, InjectedState]) -> int:
    """Count messages in the conversation so far."""
    return len(state["messages"])  # InjectedState: hidden from the LLM, filled by LangGraph


@tool
def book_flight(destination: str) -> str:
    """Book a flight. Requires human approval."""
    ok = interrupt(f"Book flight to {destination}?")
    return f"Booked {destination}" if ok == "yes" else "Booking declined"


llm = get_llm([
    AIMessage(content="", tool_calls=[{"name": "count_messages", "args": {}, "id": "c1"}]),
    AIMessage(content="", tool_calls=[{"name": "book_flight", "args": {"destination": "Paris"}, "id": "c2"}]),
    AIMessage(content="Your flight to Paris is booked."),
])

agent = create_react_agent(
    model=llm,
    tools=[count_messages, book_flight],
    prompt="You are a travel assistant.",
    checkpointer=InMemorySaver(),
)

if __name__ == "__main__":
    cfg = {"configurable": {"thread_id": "trip"}}
    paused = agent.invoke({"messages": [("user", "Book me a flight to Paris")]}, cfg)
    print("interrupt:", paused["__interrupt__"][0].value)

    out = agent.invoke(Command(resume="yes"), cfg)
    print(out["messages"][-1].content)
    if is_offline():
        tool_results = [m.content for m in out["messages"] if type(m).__name__ == "ToolMessage"]
        assert tool_results == ["2", "Booked Paris"], tool_results
        assert out["messages"][-1].content == "Your flight to Paris is booked."
