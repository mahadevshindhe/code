import time

import pytest
from lab06_caching import forecast


@pytest.fixture
def app(open_app, tmp_path):
    at = open_app("lab06_caching.py")
    at.secrets["inventory_db_url"] = f"sqlite:///{(tmp_path / 'test.db').as_posix()}"
    at.run()
    assert not at.exception
    return at


def stock(app, name):
    return app.dataframe[0].value.set_index("name").loc[name, "qty"]


def sell(app, name, qty):
    app.selectbox(key="item").set_value(name)
    app.number_input(key="qty").set_value(qty)
    app.form_submit_button[0].click().run()


def test_sale_updates_the_cached_table(app):
    assert stock(app, "Monitor") == 8
    sell(app, "Monitor", 3)
    assert stock(app, "Monitor") == 5
    assert app.toast[0].value == "Sold 3 x Monitor"


def test_cannot_oversell(app):
    sell(app, "Monitor", 9)
    assert app.error[0].value == "Not enough stock."
    assert stock(app, "Monitor") == 8


def test_search_input_is_a_bound_parameter(app):
    app.text_input(key="search").set_value("mo").run()
    assert list(app.dataframe[0].value["name"]) == ["Monitor", "Mouse"]
    app.text_input(key="search").set_value("' OR 1=1 --").run()
    assert not app.exception
    assert app.info[0].value == "Nothing matches."


def timed(*args, **kwargs):
    start = time.perf_counter()
    forecast(*args, **kwargs)
    return time.perf_counter() - start


def test_cache_key_is_the_arguments_except_underscored_ones():
    assert timed("Mouse", 7) >= 1
    assert timed("Mouse", 7) < 0.5, "hit"
    assert timed("Mouse", 7, _conn=object()) < 0.5, "_conn is ignored, and needn't be hashable"
    assert timed("Mouse", 8) >= 1, "a new argument is a miss"
    forecast.clear()
    assert timed("Mouse", 7) >= 1, "cleared"
