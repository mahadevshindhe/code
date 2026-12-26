import pandas as pd
import pytest
from lab02_widgets import convert, profile


@pytest.mark.parametrize("value, kind, source, target, expected", [
    (1, "Length", "km", "m", 1000),
    (1, "Length", "mile", "km", 1.609344),
    (100, "Temperature", "C", "F", 212),
    (-40, "Temperature", "F", "C", -40),
    (0, "Temperature", "K", "C", -273.15),
])
def test_convert(value, kind, source, target, expected):
    assert convert(value, kind, source, target) == pytest.approx(expected)


def test_profile_counts_missing_and_distinct():
    out = profile(pd.DataFrame({"a": [1, 1, None], "b": ["x", "y", "z"]}))
    assert list(out["missing"]) == [1, 0]
    assert list(out["distinct"]) == [1, 3]


@pytest.fixture
def app(open_app):
    at = open_app("lab02_widgets.py").run()
    assert not at.exception
    return at


def test_changing_the_kind_changes_the_units(app):
    app.segmented_control(key="kind").set_value("Temperature").run()
    app.number_input(key="value").set_value(100.0).run()
    assert app.metric[0].value == "212 F"


def test_upload_shows_a_profile(app):
    assert app.info[0].value.startswith("Upload")
    app.file_uploader(key="csv").upload("people.csv", b"name,age\nAna,30\nBo,\n").run()
    assert app.success[0].value == "people.csv: 2 rows, 2 columns"
    assert list(app.dataframe[0].value["missing"]) == [0, 1]


@pytest.mark.parametrize("content", [b"", b"\xff\xfe\x00bad", b'a,b\n"unclosed'])
def test_bad_upload_is_an_error_message_not_a_crash(app, content):
    app.file_uploader(key="csv").upload("bad.csv", content).run()
    assert not app.exception
    assert "readable CSV" in app.error[0].value
