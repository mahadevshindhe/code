# Level 1 – Foundations and the rerun model

Topics 1–10. Lab: [`lab01_foundations.py`](../labs/apps/lab01_foundations.py).

---

## 1. What Streamlit is

Streamlit turns a Python script into a web app. You write no HTML, no JavaScript and no request handlers: each `st.` call adds an element to the page.

```python
import streamlit as st

st.title("Hello")
name = st.text_input("Your name")
if name:
    st.write(f"Hello, {name}")
```

| Good fit | Poor fit |
|---|---|
| dashboards, internal tools, ML demos, chat front ends | pixel-perfect public sites, SEO pages |
| small teams of Python developers | offline or native mobile apps |
| hundreds of users doing data work | very high traffic with tiny interactions |

**Senior view.** Each connected user holds a WebSocket and server memory (session state, uploaded files). Capacity depends on concurrent sessions, not requests per second.

---

## 2. Install and run

```bash
python -m venv .venv && . .venv/bin/activate     # Windows: .venv\Scripts\activate
pip install streamlit
streamlit hello                                   # built-in demo
streamlit run app.py                              # http://localhost:8501
streamlit run app.py --server.port 8502 -- --my-arg 1   # after `--`: arguments for your script
streamlit docs st.button                          # offline docs for your installed version
```

`python app.py` doesn't start a server: it only prints a warning. Always use `streamlit run`, unless you use `st.App` (topic 92).

---

## 3. The rerun model

This is the one idea everything else follows from: **on every interaction, Streamlit runs your whole script again, top to bottom.**

```text
click / type / select
      |
      v
browser --(new widget value)--> server --> run script from line 1 --> send changed elements --> browser
```

- Ordinary variables start fresh on each run.
- A widget call returns the widget's *current* value: `st.text_input(...)` is both "draw it" and "read it".
- To remember anything else, use `st.session_state` (topic 33).

```python
count = 0
if st.button("Add"):
    count += 1          # always 0 or 1: count is reset at the top of each run
st.write(count)
```

**Senior view.** The model trades efficiency for simplicity: no callbacks to wire up, and the page is always a function of state. You win the efficiency back with caching (Level 6) and fragments (topic 41).

**Pitfalls.** Side effects at the top level (writing to a database, sending mail) repeat on every rerun. Put them behind a button or a form.

---

## 4. Client, server and session

| Piece | Lifetime |
|---|---|
| Server process | until you stop it; caches live here, shared by all users |
| Session | one browser tab's connection; owns `st.session_state` |
| Script run | one interaction; owns local variables |

Python runs on the server only. `open("file.csv")` reads the server's disk, never the user's.

A browser refresh, or a second tab, starts a **new session** with empty session state.

---

## 5. Development loop

Save the file and Streamlit offers to rerun it. Set `server.runOnSave = true` to do it automatically. Edits to imported modules are picked up too.

Keys in the browser: `r` reruns, `c` clears the cache.

---

## 6. Text elements

| Call | Use |
|---|---|
| `st.title`, `st.header`, `st.subheader` | headings; one title per page. `divider="blue"` adds a line |
| `st.markdown` | formatted text |
| `st.caption` | small grey text |
| `st.text` | literal, fixed-width text, no Markdown |
| `st.code(body, language=)` | code with a copy button |
| `st.latex` | formulas |
| `st.badge` | a small coloured label |
| `st.html` | sanitised HTML; scripts are stripped by default |

Markdown extras work in most labels too: `:green[text]`, `:material/home:` icons, `:small[text]`.

**Pitfalls.** `unsafe_allow_html=True` with user input is an injection risk. Leave it off.

---

## 7. `st.write`

`st.write` picks a renderer from the type: string → Markdown, DataFrame → interactive table, dict → JSON, figure → chart, exception → traceback. It takes several arguments: `st.write("Total:", total)`.

**Senior view.** `st.write` is great while exploring. In finished code, prefer the specific call (`st.dataframe`, `st.json`): it has options and the reader knows what appears.

---

## 8. Magic

A bare expression on its own line is passed to `st.write`:

```python
"Hello from **magic**"
df
```

It works in the main script and its pages, not in imported modules. Turn it off with `runner.magicEnabled = false`.

**Pitfalls.** A forgotten expression such as `items.pop()` prints its result on the page. Assign it, or use an explicit call.

---

## 9. Output order and placeholders

Elements appear in the order their calls run. When you need a different order, reserve a slot first:

```python
greeting = st.empty()                 # holds one element, replaceable
name = st.text_input("Your name")
greeting.header(f"Hello, {name}!")    # drawn above the input
```

`st.empty()` holds one element. `st.container()` holds many.

---

## 10. Page setup and self-documentation

```python
st.set_page_config(page_title="Sales", page_icon=":material/bar_chart:", layout="wide")
```

- `with st.echo():` runs a block and shows its source.
- `st.help(obj)` shows an object's signature and docstring.

---

## Check yourself

1. A counter variable stays at 1 no matter how often you click. Why?
2. What survives a rerun? What survives a browser refresh?
3. Where does `open("data.csv")` look when the app is deployed?
4. How do you show a total *above* the table that determines it?
5. Why is sending an email at the top level of the script a bug?
