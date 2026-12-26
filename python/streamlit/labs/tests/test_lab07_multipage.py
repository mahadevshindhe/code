import pytest
from lab07_auth import allowed


@pytest.mark.parametrize("role, needed, ok", [
    ("viewer", "viewer", True), ("viewer", "admin", False), ("analyst", "analyst", True),
    ("admin", "analyst", True), (None, "viewer", False), ("hacker", "viewer", False)])
def test_allowed(role, needed, ok):
    assert allowed(role, needed) is ok


@pytest.fixture
def login(open_app):
    def _login(role):
        at = open_app("lab07_multipage/app.py").run()
        assert at.title[0].value == "Log in"
        at.selectbox(key="login_role").set_value(role).run()
        at.button[0].click().run()
        assert not at.exception
        return at
    return _login


def test_login_then_logout(login):
    at = login("viewer")
    assert at.title[0].value == "Home"
    at.button(key="logout").click().run()
    assert at.title[0].value == "Log in"
    assert "demo_role" not in at.session_state


def test_unregistered_page_cannot_be_opened(login):
    with pytest.raises(ValueError):
        login("viewer").switch_page("app_pages/admin.py")


def test_admin_reaches_every_page(login):
    at = login("admin")
    for page, title in [("reports", "Reports"), ("admin", "Admin"), ("home", "Home")]:
        at.switch_page(f"app_pages/{page}.py").run()
        assert not at.exception
        assert at.title[0].value == title


def test_page_guards_itself(open_app):
    # run the page alone, as if someone had registered it by mistake
    at = open_app("lab07_multipage/app_pages/admin.py")
    at.session_state["demo_role"] = "viewer"
    at.run()
    assert at.error[0].value == "This page needs the admin role."
    assert not at.title


def test_scratchpad_survives_page_switches(login):
    at = login("analyst")
    at.text_input(key="scratchpad").set_value("remember me").run()
    at.switch_page("app_pages/reports.py").run()
    at.switch_page("app_pages/home.py").run()
    assert at.text_input(key="scratchpad").value == "remember me"


@pytest.mark.parametrize("email, title", [("admin@example.com", "Admin"), ("x@example.com", None)])
def test_real_login_maps_email_to_role(open_app, email, title):
    at = open_app("lab07_multipage/app.py")
    at.user = {"is_logged_in": True, "email": email}
    at.session_state["demo_role"] = "admin"   # must not override a real identity
    at.run()
    if title:
        at.switch_page("app_pages/admin.py").run()
        assert at.title[0].value == title
    else:
        with pytest.raises(ValueError):
            at.switch_page("app_pages/admin.py")
