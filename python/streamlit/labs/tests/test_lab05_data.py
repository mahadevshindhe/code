import pandas as pd
import pytest
from lab05_data import by_region, filter_sales, load_sales, page_of, target_errors


def test_load_sales_is_repeatable_and_callers_get_their_own_copy():
    first = load_sales(days=5)
    assert len(first) == 15
    first["units"] = 0
    assert load_sales(days=5)["units"].sum() > 0, "cache_data returns a copy: mutation can't leak"


def test_filter_and_group():
    df = load_sales(days=10)
    out = filter_sales(df, ["North"], 20)
    assert set(out["region"]) == {"North"} and out["units"].min() >= 20
    assert by_region(df)["revenue"].sum() == pytest.approx(df["revenue"].sum())


def test_last_page_is_short():
    df = pd.DataFrame({"n": range(23)})
    assert [len(page_of(df, p)) for p in (1, 2, 3)] == [10, 10, 3]


@pytest.mark.parametrize("rows, bad", [
    ([("North", 1.0), ("South", 2.0)], 0),
    ([("North", 1.0), ("North", 2.0)], 1),
    ([("North", -1.0)], 1),
    ([(None, None)], 2),
])
def test_target_errors(rows, bad):
    assert len(target_errors(pd.DataFrame(rows, columns=["region", "target"]))) == bad


@pytest.fixture
def app(open_app):
    at = open_app("lab05_data.py").run()
    assert not at.exception
    return at


def test_filters_drive_every_view(app):
    app.multiselect(key="regions").set_value(["West"]).run()
    assert app.metric[2].value == "90"
    assert list(app.dataframe(key="summary").value["region"]) == ["West"]


def test_filtering_on_a_late_page_does_not_leave_an_empty_table(app):
    app.pagination[0].set_value(27).run()
    app.multiselect(key="regions").set_value(["West"]).run()
    assert app.pagination[0].value == 1
    assert len(app.table[0].value) == 10


def test_empty_result_stops_the_script_early(app):
    app.multiselect(key="regions").set_value([]).run()
    assert not app.exception
    assert app.warning[0].value == "No rows match these filters."
    assert not app.dataframe


def test_echarts_spec(app):
    assert app.echarts_chart[0].spec["series"][0]["type"] == "pie"
