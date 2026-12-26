import pytest
from lab08_chat import gradient, stream_reply, tone


def test_stream_reply_sees_the_history():
    history = [{"role": "user", "content": "a"}, {"role": "assistant", "content": "b"},
               {"role": "user", "content": "hi there"}]
    chunks = list(stream_reply(history, delay=0))
    assert len(chunks) > 1, "it streams"
    assert "".join(chunks).strip() == "(turn 2) You said: hi there"


def test_media_shapes():
    assert tone(440, seconds=1).shape == (16_000,)
    assert gradient(10).shape == (10, 10, 3)


@pytest.fixture
def app(open_app):
    at = open_app("lab08_chat.py").run()
    assert not at.exception
    at.slider(key="delay").set_value(0.0).run()
    return at


def say(app, text):
    app.chat_input(key="prompt").set_value(text).run()


def test_conversation_is_replayed(app):
    say(app, "hello")
    say(app, "again")
    assert [m.name for m in app.chat_message] == ["user", "assistant"] * 2
    assert "(turn 2) You said: again" in app.chat_message[3].markdown[0].value


def test_model_failure_keeps_the_history_valid(app):
    say(app, "hello")
    say(app, "fail")
    assert not app.exception
    assert "model unavailable" in app.error[0].value
    assert [m["role"] for m in app.session_state["messages"]] == ["user", "assistant"]


def test_feedback_is_stored_with_its_message(app):
    say(app, "hello")
    app.feedback(key="rate_1").set_value(1).run()
    assert app.session_state["messages"][1]["rating"] == 1


def test_attachment(app):
    app.chat_input(key="prompt").set_value("see file").upload("a.txt", b"12345").run()
    assert "[attached a.txt, 5 bytes]" in app.session_state["messages"][0]["content"]


def test_clear(app):
    say(app, "hello")
    app.button(key="clear").click().run()
    assert not app.chat_message
