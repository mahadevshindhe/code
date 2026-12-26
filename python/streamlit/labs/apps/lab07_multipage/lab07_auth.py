"""Who is the user, and what may they see? Plain functions, so they're easy to test."""
import streamlit as st

ROLES = ["viewer", "analyst", "admin"]            # least to most privileged
ADMIN_EMAILS = {"admin@example.com"}              # real apps: a database table or an OIDC claim


def allowed(role: str | None, needed: str) -> bool:
    return role in ROLES and ROLES.index(role) >= ROLES.index(needed)


def current_role() -> str | None:
    """None when nobody is logged in."""
    if st.user.get("is_logged_in"):               # real login, once [auth] is in secrets.toml
        return "admin" if st.user.get("email") in ADMIN_EMAILS else "viewer"
    # shortcut: anyone can pick any role here, replace with st.login() before deploying
    return st.session_state.get("demo_role")


def require(needed: str) -> None:
    """Call first in a protected page: hiding a page from the menu is not access control."""
    if not allowed(current_role(), needed):
        st.error(f"This page needs the {needed} role.")
        st.stop()
