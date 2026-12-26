import streamlit as st
from lab07_auth import allowed, current_role

st.title("Home")
st.write(f"Your role: **{current_role()}**")
# survives page switches; without persist_state it would reset each time you leave this page
st.text_input("Scratchpad", key="scratchpad", persist_state="session")
if allowed(current_role(), "analyst"):
    st.page_link("app_pages/reports.py", label="Go to reports", icon=":material/arrow_forward:")
