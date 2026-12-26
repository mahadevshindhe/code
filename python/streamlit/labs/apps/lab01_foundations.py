"""Lab 01 - Hello dashboard: the rerun model and text output (docs Level 1, topics 1-10).

Run: streamlit run apps/lab01_foundations.py
"""
import pandas as pd
import streamlit as st

st.set_page_config(page_title="Hello dashboard", page_icon=":material/waving_hand:")

# --- the rerun model ---------------------------------------------------------
# The whole file runs top to bottom on every interaction, so `local_runs` is always 1.
local_runs = 0
local_runs += 1
st.session_state.setdefault("runs", 0)
st.session_state.runs += 1

st.title("Hello dashboard")
st.caption("Every click reruns this script from line 1.")

# --- output order is separate from execution order ---------------------------
greeting = st.empty()   # reserve the slot now, fill it after the widget below has a value
name = st.text_input("Your name", value="world", key="name")
greeting.header(f"Hello, {name}!")

st.button("Rerun")      # needs no `if`: clicking any button reruns the script
left, right = st.columns(2)
left.metric("Local variable", local_runs)
right.metric("Session state", st.session_state.runs)

# --- text elements -----------------------------------------------------------
st.subheader("Text elements", divider="blue")
st.markdown("**Bold**, _italic_, :green[colour], :material/check: icons and `code`.")
st.badge("stable", icon=":material/verified:", color="green")
st.latex(r"\bar{x} = \frac{1}{n}\sum_{i=1}^{n} x_i")
st.code("streamlit run app.py", language="bash")
st.text("Plain text: **not** rendered as Markdown.")

# --- st.write picks a renderer from the type ---------------------------------
st.subheader("st.write and magic", divider="blue")
scores = pd.DataFrame({"player": ["Ana", "Bo"], "score": [12, 9]})
st.write("Average score:", scores["score"].mean())
st.write({"kind": "dict", "rendered_as": "json"})

"Magic: a bare expression on its own line is passed to `st.write`."
scores

with st.echo():
    # st.echo shows the code it runs
    total = int(scores["score"].sum())
    st.write("Total:", total)
