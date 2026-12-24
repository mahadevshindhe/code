"""11 - Network / swarm style: agents hand off to each other directly with handoff TOOLS.

A handoff tool returns Command(goto=<agent>, graph=Command.PARENT) to jump between
agent subgraphs in the parent graph. Each agent here is a prebuilt ReAct agent.
"""
import sys
from pathlib import Path
from typing import Annotated

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm, is_offline  # noqa: E402

from langchain_core.messages import AIMessage, ToolMessage
from langchain_core.tools import InjectedToolCallId, tool
from langgraph.graph import START, MessagesState, StateGraph
from langgraph.prebuilt import InjectedState, create_react_agent
from langgraph.types import Command


def make_handoff(agent_name: str):
    @tool(f"transfer_to_{agent_name}", description=f"Transfer the conversation to {agent_name}.")
    def handoff(
        state: Annotated[dict, InjectedState], tool_call_id: Annotated[str, InjectedToolCallId]
    ) -> Command:
        ack = ToolMessage(content=f"Transferred to {agent_name}", tool_call_id=tool_call_id)
        # Send the agent's messages too: the parent must see the AIMessage holding this tool
        # call, or the ToolMessage dangles and real model APIs reject the history.
        return Command(goto=agent_name, graph=Command.PARENT, update={"messages": state["messages"] + [ack]})
    return handoff


@tool
def lookup_hotel(city: str) -> str:
    """Find a hotel in a city."""
    return f"Hotel Central, {city}"


flight_agent = create_react_agent(
    get_llm([
        AIMessage(content="", tool_calls=[{"name": "transfer_to_hotel_agent", "args": {}, "id": "h1"}]),
    ]),
    tools=[make_handoff("hotel_agent")],
    prompt="You book flights. Transfer hotel questions to hotel_agent.",
    name="flight_agent",
)
hotel_agent = create_react_agent(
    get_llm([
        AIMessage(content="", tool_calls=[{"name": "lookup_hotel", "args": {"city": "Rome"}, "id": "l1"}]),
        AIMessage(content="I found Hotel Central, Rome for you."),
    ]),
    tools=[lookup_hotel, make_handoff("flight_agent")],
    prompt="You book hotels. Transfer flight questions to flight_agent.",
    name="hotel_agent",
)

builder = StateGraph(MessagesState)
builder.add_node(flight_agent, destinations=("hotel_agent",))  # destinations: only for drawing
builder.add_node(hotel_agent, destinations=("flight_agent",))
builder.add_edge(START, "flight_agent")
graph = builder.compile()

if __name__ == "__main__":
    out = graph.invoke({"messages": [("user", "I need a hotel in Rome")]})
    for m in out["messages"]:
        print(f"[{type(m).__name__}:{getattr(m, 'name', None)}] {m.content}")
    if is_offline():
        kinds = [type(m).__name__ for m in out["messages"]]
        assert kinds == ["HumanMessage", "AIMessage", "ToolMessage", "AIMessage", "ToolMessage", "AIMessage"], kinds
        assert out["messages"][-1].content == "I found Hotel Central, Rome for you."
