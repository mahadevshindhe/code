"""Lab 10 - Capstone: expense tracker (docs Level 10, topics 96-102).

Run: streamlit run apps/lab10_expenses/app.py
Data goes to expenses.db next to this file; set EXPENSES_DB to use another path.
"""
import streamlit as st

st.set_page_config(page_title="Expenses", page_icon=":material/receipt_long:", layout="wide")

page = st.navigation([
    st.Page("app_pages/dashboard.py", title="Dashboard", icon=":material/dashboard:", default=True),
    st.Page("app_pages/add.py", title="Add", icon=":material/add:"),
    st.Page("app_pages/budgets.py", title="Budgets", icon=":material/savings:"),
], position="top")

# a message set before st.rerun() or st.switch_page() is shown by the next run
if message := st.session_state.pop("flash", None):
    st.toast(message, icon=":material/check:")

page.run()
