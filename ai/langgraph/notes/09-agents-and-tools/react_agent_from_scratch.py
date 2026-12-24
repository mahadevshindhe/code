"""09 - A tool-calling (ReAct) agent built by hand: LLM node <-> ToolNode loop.

Offline: a scripted model emits the tool call, then the final answer.
Online: set OPENAI_API_KEY and a real model decides.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from common.llm import get_llm, is_offline  # noqa: E402

from langchain_core.messages import AIMessage, SystemMessage
from langchain_core.tools import tool
from langgraph.checkpoint.memory import InMemorySaver
from langgraph.graph import START, MessagesState, StateGraph
from langgraph.prebuilt import ToolNode, tools_condition


@tool
def multiply(a: int, b: int) -> int:
    """Multiply two integers."""
    return a * b


@tool
def get_weather(city: str) -> str:
    """Return the current weather for a city."""
    return f"It is sunny in {city}."


tools = [multiply, get_weather]

llm = get_llm([
    AIMessage(content="", tool_calls=[{"name": "multiply", "args": {"a": 6, "b": 7}, "id": "call_1"}]),
    AIMessage(content="6 x 7 = 42"),
])
llm_with_tools = llm.bind_tools(tools)  # sends tool JSON schemas to the model


def agent(state: MessagesState) -> dict:
    system = SystemMessage(content="You are a helpful assistant. Use tools when useful.")
    return {"messages": [llm_with_tools.invoke([system] + state["messages"])]}


builder = StateGraph(MessagesState)
builder.add_node("agent", agent)
builder.add_node("tools", ToolNode(tools))            # runs every tool_call in the last AIMessage
builder.add_edge(START, "agent")
builder.add_conditional_edges("agent", tools_condition)  # tool_calls? -> "tools" : END
builder.add_edge("tools", "agent")                     # feed tool results back to the LLM
graph = builder.compile(checkpointer=InMemorySaver())

if __name__ == "__main__":
    cfg = {"configurable": {"thread_id": "agent-1"}}
    out = graph.invoke({"messages": [("user", "What is 6 times 7?")]}, cfg)
    for m in out["messages"]:
        m.pretty_print()
    if is_offline():
        kinds = [type(m).__name__ for m in out["messages"]]
        assert kinds == ["HumanMessage", "AIMessage", "ToolMessage", "AIMessage"], kinds
        assert out["messages"][2].content == "42"
        assert out["messages"][-1].content == "6 x 7 = 42"
