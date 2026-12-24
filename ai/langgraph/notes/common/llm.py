"""Shared model factory for the examples.

Uses ChatOpenAI when OPENAI_API_KEY is set, otherwise a scripted fake model so
every example runs offline and deterministically (handy for learning and CI).
"""
import itertools
import os
from typing import Any, Sequence

from langchain_core.language_models.fake_chat_models import GenericFakeChatModel
from langchain_core.messages import AIMessage


class ScriptedChatModel(GenericFakeChatModel):
    """Fake chat model that replays scripted AIMessages and accepts bind_tools/with_structured_output."""

    def bind_tools(self, tools: Sequence[Any], **kwargs: Any):
        return self  # shortcut: ignores tool schemas, the script already holds the tool_calls

    def with_structured_output(self, schema, **kwargs: Any):
        # Scripted message content is the JSON of the schema instance.
        return self | (lambda msg: schema.model_validate_json(msg.content))


def get_llm(script: list[AIMessage | str] | None = None):
    """Real model if a key is present, else replay `script` (strings become AIMessages)."""
    if os.getenv("OPENAI_API_KEY"):
        from langchain_openai import ChatOpenAI

        return ChatOpenAI(model=os.getenv("OPENAI_MODEL", "gpt-4o-mini"), temperature=0)
    msgs = [m if isinstance(m, AIMessage) else AIMessage(content=m) for m in (script or [])]
    return ScriptedChatModel(messages=itertools.cycle(msgs))  # cycle so a graph can be invoked repeatedly


def is_offline() -> bool:
    return not os.getenv("OPENAI_API_KEY")
