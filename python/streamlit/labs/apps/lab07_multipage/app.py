"""Lab 07 - Role-based multipage app (docs Level 7, topics 65-74).

Run: streamlit run apps/lab07_multipage/app.py
The entrypoint is a frame: it runs on every rerun of every page.
"""
import streamlit as st
from lab07_auth import ROLES, allowed, current_role

st.set_page_config(page_title="Team portal", page_icon=":material/hub:")


def login_page() -> None:
    st.title("Log in")
    st.caption("Demo login. With [auth] configured, this would be a button calling st.login().")
    role = st.selectbox("Role", ROLES, key="login_role")
    if st.button("Log in", type="primary"):
        st.session_state.demo_role = role
        st.rerun()


def logout() -> None:
    st.session_state.clear()     # drop everything the previous user loaded
    if st.user.get("is_logged_in"):
        st.logout()


role = current_role()
if role is None:
    page = st.navigation([st.Page(login_page, title="Log in")], position="hidden")
else:
    home = st.Page("app_pages/home.py", title="Home", icon=":material/home:", default=True)
    reports = st.Page("app_pages/reports.py", title="Reports", icon=":material/bar_chart:")
    admin = st.Page("app_pages/admin.py", title="Admin", icon=":material/shield:")
    sections = {"General": [home]}
    if allowed(role, "analyst"):
        sections["Analysis"] = [reports]
    if allowed(role, "admin"):
        sections["Manage"] = [admin]
    page = st.navigation(sections)
    st.sidebar.caption(f"Signed in as {role}")
    st.sidebar.button("Log out", on_click=logout, key="logout")

page.run()
