# Level 8 – Chat, streaming and media

Topics 75–83. Lab: [`lab08_chat.py`](../labs/apps/lab08_chat.py).

---

## 75. Chat elements

```python
with st.chat_message("assistant"):
    st.write("Hello!")               # any element works: charts, tables, images

prompt = st.chat_input("Ask something")   # None, or the text for one run
```

`"user"` and `"assistant"` have built-in avatars. Pass `avatar=` for your own.

---

## 76. The chat loop

The page is redrawn on every rerun, so keep the history yourself:

```python
messages = st.session_state.setdefault("messages", [])
for m in messages:                                    # 1. replay
    with st.chat_message(m["role"]):
        st.markdown(m["content"])

if prompt := st.chat_input():                         # 2. new message
    messages.append({"role": "user", "content": prompt})
    with st.chat_message("user"):
        st.markdown(prompt)
    with st.chat_message("assistant"):
        answer = st.write_stream(reply(messages))     # 3. stream
    messages.append({"role": "assistant", "content": answer})
```

---

## 77. Streaming

`st.write_stream` takes a generator (or an async generator, or an OpenAI or LangChain stream), draws chunks as they arrive, and returns the full text.

For other clients, write a small generator that yields text. With the Anthropic SDK:

```python
def reply(messages):
    with client.messages.stream(model=MODEL, max_tokens=1024, messages=messages) as stream:
        yield from stream.text_stream
```

Create the client in a `st.cache_resource` function and read the key from `st.secrets`. Lab08's `stream_reply` has the same shape, so you can swap a real client in.

---

## 78. Stopping and double submits

`st.chat_input(submit_mode=...)` decides what happens while the script runs:

| Mode | Behaviour |
|---|---|
| `"submit"` (default) | a new message interrupts the current run |
| `"disable"` | input is locked until the run ends |
| `"stop"` | the send button becomes a stop button |

**Pitfalls.** When a run is interrupted, the code after `write_stream` never runs: the partial answer isn't saved, and the history ends with a user message. Some model APIs reject two user messages in a row.

---

## 79. Errors and limits

- Catch the client's errors, show `st.error`, and remove the unanswered user message, so a retry is valid. Lab08: type `fail`.
- Send only recent messages (`messages[-MAX_HISTORY:]`). Models have context limits and each token costs money.
- Limit use per user in a public app: a script can call your paid API through your UI.

---

## 80. Attachments, voice and feedback

```python
msg = st.chat_input("Ask", accept_file="multiple", file_type=["pdf", "txt"], accept_audio=True)
if msg:
    msg.text, msg.files, msg.audio
```

With `accept_file` or `accept_audio`, the result is an object instead of a string.

`st.feedback("thumbs")` returns 0 or 1. Store the rating with its message, as lab08 does. The widget's own state isn't a record.

---

## 81. Showing the work

For agents, show each step in `st.status("Searching...")`, and collapse it when done. Put long reasoning in an expander.

---

## 82. Media

| Call | Accepts |
|---|---|
| `st.image` | path, URL, bytes, PIL image, NumPy array |
| `st.audio`, `st.video` | path, URL, bytes; NumPy array for audio, with `sample_rate` |
| `st.pdf` | path, URL, bytes; needs `pip install "streamlit[pdf]"` |

`st.image(clamp=True)` limits array values to the valid range. Give images an `alt` text, and videos `subtitles`.

---

## 83. Embedding HTML

- `st.html(body)`: sanitised HTML or CSS in the page. JavaScript is ignored by default.
- `st.iframe(src)`: a URL, a local file (`Path`) or an HTML string, in a frame where scripts run.

The older `st.components.v1.html` and `v1.iframe` are deprecated in favour of `st.iframe`.

**Pitfalls.** Never pass user or model output to `st.iframe` as HTML: its scripts can reach your app. Model output belongs in `st.markdown`, with `unsafe_allow_html` off.

---

## Check yourself

1. Why must you redraw the whole conversation on each rerun?
2. What does `st.write_stream` return, and why do you need it?
3. The user presses stop halfway. What's in your history?
4. Why remove the user's message after a model error?
5. Which of `st.html` and `st.iframe` is safe for untrusted text? Is either the best choice?
