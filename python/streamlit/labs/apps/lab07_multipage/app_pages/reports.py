import streamlit as st
from lab07_auth import require

require("analyst")
st.title("Reports")
year = st.selectbox("Year", [2026, 2025, 2024], key="year", bind="query-params")   # shareable: ?year=2025
st.bar_chart({"Q1": year % 7, "Q2": year % 5, "Q3": year % 9, "Q4": year % 4}, alt=f"Quarterly results for {year}")
if st.button("Back home"):
    st.switch_page("app_pages/home.py")
