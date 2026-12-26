"""The seam between Streamlit and the store: caching in, cache clearing out."""
import os
from pathlib import Path

import pandas as pd
import streamlit as st
from expense_store import Store


@st.cache_resource
def _store(path: str) -> Store:
    return Store(path)


def store() -> Store:
    return _store(os.environ.get("EXPENSES_DB", str(Path(__file__).parent / "expenses.db")))


# changed() clears this after our own writes; the ttl catches writes made outside the app
@st.cache_data(ttl="1m", show_spinner=False)
def _expenses(path: str) -> pd.DataFrame:
    return _store(path).expenses()


def expenses() -> pd.DataFrame:
    return _expenses(store().path)


def changed(message: str) -> None:
    """Call after every write."""
    _expenses.clear()
    st.session_state.flash = message
