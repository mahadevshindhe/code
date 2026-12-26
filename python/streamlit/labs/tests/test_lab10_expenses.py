import io

import pandas as pd
import pytest
from expense_store import Store, budget_status, clean_row, month_of, parse_csv, to_cents


class TestStore:
    @pytest.mark.parametrize("raw, cents", [("12.50", 1250), ("0.10", 10), (" 3 ", 300), (4.35, 435)])
    def test_to_cents(self, raw, cents):
        assert to_cents(raw) == cents

    @pytest.mark.parametrize("raw", ["", "abc", "0", "-5", "1.005", "nan", "Infinity", None])
    def test_to_cents_rejects(self, raw):
        with pytest.raises(ValueError):
            to_cents(raw)

    def test_parse_csv_keeps_good_rows_and_reports_bad_lines(self):
        rows, errors = parse_csv(io.StringIO(
            "date,category,note,amount\n2026-01-05,Food,,4.20\n2026-13-01,Food,x,1\n2026-01-06,Pets,x,1\n"))
        assert rows == [("2026-01-05", "Food", "", 420)]
        assert [e.split(":")[0] for e in errors] == ["line 3", "line 4"]
        assert parse_csv(io.StringIO("date,amount\n"))[1] == ["missing columns: category, note"]

    def test_failed_batch_is_rolled_back(self, tmp_path):
        store = Store(tmp_path / "t.db")
        with pytest.raises(Exception):
            store.add([("2026-01-01", "Food", "", 100), ("2026-01-01", "Food", "", -1)])
        assert store.expenses().empty

    def test_budget_status(self, tmp_path):
        store = Store(tmp_path / "t.db")
        store.add([("2026-01-01", "Food", "", 1001), ("2026-02-01", "Food", "", 5)])
        out = budget_status(month_of(store.expenses(), "2026-01"), {"Food": 1000, "Fun": 500})
        assert list(out["over"]) == [True, False]
        assert list(out["spent"]) == [10.01, 0.0]


@pytest.fixture
def db(tmp_path, monkeypatch):
    path = tmp_path / "app.db"
    monkeypatch.setenv("EXPENSES_DB", str(path))
    return Store(path)


@pytest.fixture
def app(db, open_app):
    at = open_app("lab10_expenses/app.py").run()
    assert not at.exception
    return at


def test_empty_state(app):
    assert app.info[0].value == "No expenses yet."


def test_add_form_validates_then_saves(app, db):
    app.switch_page("app_pages/add.py").run()
    app.text_input(key="amount").set_value("abc")
    app.form_submit_button[0].click().run()
    assert "not a number" in app.error[0].value
    assert db.expenses().empty

    app.text_input(key="amount").set_value("12.50")
    app.form_submit_button[0].click().run()
    assert not app.exception
    assert app.title[0].value == "Dashboard"
    assert app.metric[0].value == "12.5"   # raw value: the browser applies format="dollar"
    assert app.toast[0].value == "Expense added"


def test_import_writes_once(app, db):
    app.switch_page("app_pages/add.py").run()
    app.file_uploader(key="csv").upload("e.csv", b"date,category,note,amount\n2026-01-05,Food,lunch,4.20\nbad,Food,,1\n").run()
    assert db.expenses().empty, "uploading only previews"
    assert app.error[0].value.startswith("line 3")
    app.button(key="import").click().run()
    app.run()
    assert len(db.expenses()) == 1


def test_delete_needs_a_selection_and_a_confirmation(db, open_app):
    db.add([("2026-01-05", "Food", "keep", 100), ("2026-01-06", "Food", "drop", 200)])
    app = open_app("lab10_expenses/app.py").run()
    assert app.button(key="delete").disabled
    app.session_state["table_2026-01"] = {"selection": {"rows": [0], "columns": [], "cells": []}}
    app.run()
    app.button(key="delete").click().run()
    assert len(db.expenses()) == 2, "the dialog asks first"
    app.button(key="confirm_delete").click().run()
    assert not app.exception
    assert list(db.expenses()["note"]) == ["keep"]


def test_over_budget_warning(db, open_app):
    db.add([("2026-01-05", "Food", "", 1500)])
    db.set_budgets({"Food": 1000})
    app = open_app("lab10_expenses/app.py").run()
    assert app.warning[0].value == "Food is over budget."
    assert app.progress[0].value == 100


def test_saving_untouched_budgets_changes_nothing(db, open_app):
    db.set_budgets({"Food": 1234})
    app = open_app("lab10_expenses/app.py").run()
    app.switch_page("app_pages/budgets.py").run()
    app.button(key="save").click().run()
    assert not app.exception
    assert db.budgets() == {"Food": 1234}
    assert isinstance(db.expenses(), pd.DataFrame)
