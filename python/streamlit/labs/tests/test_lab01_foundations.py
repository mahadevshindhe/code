import pytest


@pytest.fixture
def app(open_app):
    at = open_app("lab01_foundations.py").run()
    assert not at.exception
    return at


def test_locals_reset_but_session_state_survives(app):
    app.button[0].click().run()
    app.button[0].click().run()
    local, session = app.metric
    assert (local.value, session.value) == ("1", "3")


def test_placeholder_is_filled_by_code_that_runs_later(app):
    assert app.header[0].value == "Hello, world!"
    app.text_input(key="name").set_value("Ana").run()
    assert app.header[0].value == "Hello, Ana!"


def test_write_and_magic_choose_a_renderer_by_type(app):
    assert any("Magic" in m.value for m in app.markdown)
    assert '"rendered_as"' in app.json[0].value
    assert list(app.dataframe[0].value["player"]) == ["Ana", "Bo"]


def test_text_is_literal_and_echo_shows_its_code(app):
    assert app.text[0].value == "Plain text: **not** rendered as Markdown."
    assert any('scores["score"].sum()' in c.value for c in app.code)
