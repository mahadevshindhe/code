import pytest


@pytest.fixture
def app(open_app):
    return open_app("lab03_layout.py").run()


def test_only_the_demo_exception_is_shown(app):
    assert [e.value for e in app.exception] == ["'missing'"]


def test_dialog_saves_through_a_callback_and_closes(app):
    app.button(key="edit").click().run()
    app.text_input(key="dlg_name").set_value("Apollo")
    app.toggle(key="dlg_alerts").set_value(False)
    app.button(key="dlg_save").click().run()
    assert app.title[0].value == "Apollo"
    assert app.session_state["settings"] == {"name": "Apollo", "alerts": False}
    with pytest.raises(KeyError):
        app.text_input(key="dlg_name")   # the full rerun closed the dialog


def test_blank_name_falls_back_to_the_default(app):
    app.button(key="edit").click().run()
    app.text_input(key="dlg_name").set_value("   ")
    app.button(key="dlg_save").click().run()
    assert app.title[0].value == "Untitled"


def test_status_finishes(app):
    app.slider(key="delay").set_value(0.0)
    app.button(key="run_checks").click().run()
    assert app.status[0].label == "All checks passed"
    assert app.status[0].state == "complete"
    assert app.progress[0].value == 100
    assert app.toast[0].value == "Checks finished"


def test_collapsed_expander_skips_its_body(app):
    assert not any("Report built" in m.value for m in app.markdown)
    app.session_state["report"] = True   # what opening it in the browser does
    app.run()
    assert any("Report built" in m.value for m in app.markdown)


def test_elements_belong_to_their_container(app):
    assert app.sidebar.header[0].value == "Controls"
    assert len(app.main.metric) == 3
    assert "st.bottom" in app.bottom.caption[0].value
