import pytest
from lab04_state import visible

TODOS = [{"id": 1, "text": "a", "done": True}, {"id": 2, "text": "b", "done": False}]


@pytest.mark.parametrize("status, ids", [("All", [1, 2]), ("Open", [2]), ("Done", [1])])
def test_visible(status, ids):
    assert [t["id"] for t in visible(TODOS, status)] == ids


@pytest.fixture
def app(open_app):
    at = open_app("lab04_state.py").run()
    assert not at.exception
    return at


def add(app, text):
    app.text_input(key="new_todo").set_value(text).run()


class TestTodo:
    def test_add_clears_the_input_and_ignores_blanks(self, app):
        add(app, "milk")
        add(app, "   ")
        assert [t["text"] for t in app.session_state["todos"]] == ["milk"]
        assert app.text_input(key="new_todo").value == ""

    def test_deleting_the_first_item_keeps_the_seconds_tick(self, app):
        add(app, "milk")
        add(app, "eggs")
        app.checkbox(key="done_2").check().run()
        app.button(key="del_1").click().run()
        assert len(app.checkbox) == 1
        assert (app.checkbox[0].label, app.checkbox[0].value) == ("eggs", True)

    def test_filter_is_read_from_the_url(self, open_app):
        at = open_app("lab04_state.py")
        at.query_params["status"] = "Done"
        at.run()
        assert at.segmented_control(key="status").value == "Done"
        # the other direction (widget -> URL) happens in browser JavaScript, so AppTest can't see it


class TestWizard:
    @pytest.fixture
    def wizard(self, app):
        return app.segmented_control(key="page").set_value("Wizard").run()

    def submit(self, at, name, age):
        at.text_input[0].set_value(name)
        at.number_input[0].set_value(age)
        at.form_submit_button[0].click().run()

    @pytest.mark.parametrize("name, age, message", [
        ("", 30, "Name is required."), ("Ana", 17, "You must be 18 or older.")])
    def test_invalid_step_stays_put(self, wizard, name, age, message):
        self.submit(wizard, name, age)
        assert wizard.error[0].value == message
        assert wizard.session_state["step"] == 1

    def test_answers_survive_going_back_and_finishing(self, wizard):
        self.submit(wizard, "Ana", 30)
        wizard.radio(key="plan").set_value("Pro").run()
        next(b for b in wizard.button if b.label == "Back").click().run()
        assert wizard.text_input[0].value == "Ana"
        wizard.form_submit_button[0].click().run()
        assert wizard.radio(key="plan").value == "Pro", "persist_state kept the hidden widget's value"
        next(b for b in wizard.button if b.label == "Finish").click().run()
        assert wizard.success[0].value == "Welcome, Ana! Plan: Pro"
