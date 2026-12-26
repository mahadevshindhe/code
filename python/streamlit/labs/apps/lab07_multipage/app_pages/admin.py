import streamlit as st
from lab07_auth import require

require("admin")
st.title("Admin")
st.write("Theme base:", st.get_option("theme.base"))
st.write("Browser context:", {"locale": st.context.locale, "timezone": st.context.timezone})
