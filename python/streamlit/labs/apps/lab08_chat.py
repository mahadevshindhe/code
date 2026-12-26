"""Lab 08 - Chatbot with a fake model, plus media (docs Level 8, topics 75-83).

Run: streamlit run apps/lab08_chat.py      No API key: `stream_reply` stands in for a model call.
"""
import time
from collections.abc import Iterator

import numpy as np
import streamlit as st

MAX_HISTORY = 20   # messages sent to the model: context windows and bills are finite


def stream_reply(messages: list[dict], delay: float = 0.03) -> Iterator[str]:
    """Same shape as a real LLM client: takes the history, yields text chunks."""
    question = messages[-1]["content"]
    if question.strip().lower() == "fail":
        raise ConnectionError("model unavailable")
    turn = sum(m["role"] == "user" for m in messages)
    for word in f"(turn {turn}) You said: {question}".split(" "):
        time.sleep(delay)
        yield word + " "


def tone(freq: float, seconds: float = 0.5, rate: int = 16_000) -> np.ndarray:
    return np.sin(2 * np.pi * freq * np.arange(int(seconds * rate)) / rate)


def gradient(size: int = 120) -> np.ndarray:
    ramp = np.linspace(0, 255, size, dtype=np.uint8)
    return np.dstack([np.tile(ramp, (size, 1)), np.tile(ramp[:, None], (1, size)), np.full((size, size), 128, np.uint8)])


def rate(index: int) -> None:
    st.session_state.messages[index]["rating"] = st.session_state[f"rate_{index}"]


def chat() -> None:
    messages = st.session_state.setdefault("messages", [])
    # 1. replay history: the script starts from an empty page on every rerun
    for i, message in enumerate(messages):
        with st.chat_message(message["role"]):
            st.markdown(message["content"])
            if message["role"] == "assistant":
                st.feedback("thumbs", key=f"rate_{i}", default=message.get("rating"),
                            on_change=rate, args=(i,))

    # 2. handle a new message; "stop" turns the send button into a stop button while streaming
    submitted = st.chat_input("Say something (try: fail)", accept_file="multiple",
                              file_type=["txt", "md"], submit_mode="stop", key="prompt")
    if not submitted:
        return
    prompt = submitted.text + "".join(f"\n\n[attached {f.name}, {f.size} bytes]" for f in submitted.files)
    messages.append({"role": "user", "content": prompt})
    with st.chat_message("user"):
        st.markdown(prompt)
    with st.chat_message("assistant"):
        try:
            answer = st.write_stream(stream_reply(messages[-MAX_HISTORY:], st.session_state.delay))
        except ConnectionError as exc:
            messages.pop()   # keep user/assistant turns alternating, so a retry is valid
            st.error(f"{exc}. Please try again.")
            return
    messages.append({"role": "assistant", "content": answer})
    st.rerun()   # redraw from history, which adds the feedback buttons


def media() -> None:
    st.image(gradient(), caption="A NumPy array as an image", alt="Colour gradient")
    st.audio(tone(440), sample_rate=16_000, alt="440 Hz tone")
    st.html("<p style='letter-spacing:.3em'>sanitised HTML</p>")


def main() -> None:
    st.set_page_config(page_title="Chat lab")
    st.title("Chat")
    with st.sidebar:
        st.slider("Delay per word (s)", 0.0, 0.3, 0.05, key="delay")
        if st.button("Clear chat", key="clear"):
            st.session_state.messages = []
        with st.expander("Media elements"):
            media()
    chat()


if __name__ == "__main__":
    main()
