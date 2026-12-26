"""Storage and rules for the expense tracker. No Streamlit here, so tests need no UI.

Money is stored as integer cents: floats can't represent 0.10 exactly.
"""
import datetime as dt
import sqlite3
from contextlib import closing
from decimal import Decimal, InvalidOperation
from pathlib import Path

import pandas as pd

CATEGORIES = ["Food", "Home", "Travel", "Fun", "Other"]
COLUMNS = ["date", "category", "note", "amount"]


def to_cents(amount) -> int:
    """'12.50' -> 1250. Rejects zero, negatives, NaN and fractions of a cent."""
    try:
        cents = Decimal(str(amount).strip()) * 100
    except InvalidOperation:
        raise ValueError(f"not a number: {amount!r}") from None
    if not cents.is_finite() or cents <= 0 or cents != cents.to_integral_value():
        raise ValueError(f"amount must be positive with at most 2 decimals: {amount!r}")
    return int(cents)


def clean_row(row: dict) -> tuple[str, str, str, int]:
    date = dt.date.fromisoformat(str(row["date"]).strip()).isoformat()
    if row["category"] not in CATEGORIES:
        raise ValueError(f"unknown category: {row['category']!r}")
    note = "" if pd.isna(row["note"]) else str(row["note"]).strip()
    return date, row["category"], note, to_cents(row["amount"])


def parse_csv(file) -> tuple[list[tuple], list[str]]:
    """Return (valid rows, one message per bad line)."""
    df = pd.read_csv(file, dtype=str)
    if missing := set(COLUMNS) - set(df.columns):
        return [], [f"missing columns: {', '.join(sorted(missing))}"]
    rows, errors = [], []
    for number, row in enumerate(df.to_dict("records"), start=2):   # line 1 is the header
        try:
            rows.append(clean_row(row))
        except ValueError as exc:
            errors.append(f"line {number}: {exc}")
    return rows, errors


class Store:
    """Opens a connection per call: SQLite connections can't be shared between Streamlit's threads."""

    def __init__(self, path: str | Path) -> None:
        self.path = str(path)
        with closing(self._connect()) as db, db:
            db.execute("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY, date TEXT NOT NULL,"
                       " category TEXT NOT NULL, note TEXT NOT NULL, cents INTEGER NOT NULL CHECK (cents > 0))")
            db.execute("CREATE TABLE IF NOT EXISTS budgets (category TEXT PRIMARY KEY, cents INTEGER NOT NULL)")

    def _connect(self) -> sqlite3.Connection:
        return sqlite3.connect(self.path)

    def add(self, rows: list[tuple]) -> None:
        with closing(self._connect()) as db, db:   # inner `db`: commit, or roll back on error
            db.executemany("INSERT INTO expenses (date, category, note, cents) VALUES (?, ?, ?, ?)", rows)

    def delete(self, ids: list[int]) -> None:
        with closing(self._connect()) as db, db:
            db.executemany("DELETE FROM expenses WHERE id = ?", [(int(i),) for i in ids])

    def expenses(self) -> pd.DataFrame:
        with closing(self._connect()) as db:
            df = pd.read_sql("SELECT id, date, category, note, cents FROM expenses ORDER BY date DESC, id DESC", db)
        df["date"] = pd.to_datetime(df["date"])
        df["amount"] = df["cents"] / 100   # for display only; sums use cents
        return df

    def budgets(self) -> dict[str, int]:
        with closing(self._connect()) as db:
            return dict(db.execute("SELECT category, cents FROM budgets"))

    def set_budgets(self, budgets: dict[str, int]) -> None:
        with closing(self._connect()) as db, db:
            db.execute("DELETE FROM budgets")
            db.executemany("INSERT INTO budgets VALUES (?, ?)", budgets.items())


def month_of(df: pd.DataFrame, month: str) -> pd.DataFrame:
    return df[df["date"].dt.strftime("%Y-%m") == month]


def budget_status(month_df: pd.DataFrame, budgets: dict[str, int]) -> pd.DataFrame:
    spent = month_df.groupby("category")["cents"].sum()
    return pd.DataFrame([
        {"category": c, "spent": int(spent.get(c, 0)) / 100, "budget": cents / 100,
         "over": bool(spent.get(c, 0) > cents)}
        for c, cents in budgets.items()], columns=["category", "spent", "budget", "over"])
