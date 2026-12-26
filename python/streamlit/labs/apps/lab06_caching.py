"""Lab 06 - SQLite inventory: caching, connections and secrets (docs Level 6, topics 56-64).

Run: streamlit run apps/lab06_caching.py
Uses a local inventory.db; set inventory_db_url in .streamlit/secrets.toml to point elsewhere.
"""
import time
from pathlib import Path

import pandas as pd
import streamlit as st
from sqlalchemy import text
from streamlit.errors import StreamlitSecretNotFoundError

DEFAULT_URL = f"sqlite:///{(Path(__file__).parent / 'inventory.db').as_posix()}"
SEED = [("Keyboard", 25, 49.0), ("Mouse", 40, 19.5), ("Monitor", 8, 189.0)]


def db_url() -> str:
    try:
        return st.secrets.get("inventory_db_url", DEFAULT_URL)
    except StreamlitSecretNotFoundError:   # no secrets.toml anywhere
        return DEFAULT_URL


@st.cache_resource   # one shared object per process: runs once, not once per user
def init_db(url: str) -> bool:
    conn = st.connection("inventory", type="sql", url=url)
    with conn.session as s:
        s.execute(text("CREATE TABLE IF NOT EXISTS items "
                       "(name TEXT PRIMARY KEY, qty INTEGER NOT NULL CHECK (qty >= 0), price REAL NOT NULL)"))
        if s.execute(text("SELECT COUNT(*) FROM items")).scalar() == 0:
            s.execute(text("INSERT INTO items VALUES (:n, :q, :p)"),
                      [{"n": n, "q": q, "p": p} for n, q, p in SEED])
        s.commit()
    return True


def list_items(conn, search: str) -> pd.DataFrame:
    # bound parameters, never an f-string: `search` comes from the user
    return conn.query("SELECT name, qty, price FROM items WHERE name LIKE :q ORDER BY name",
                      params={"q": f"%{search}%"}, ttl="10m", show_spinner=False)


def sell(conn, name: str, qty: int) -> bool:
    """Check and update in one statement, so two sessions can't both sell the last item."""
    with conn.session as s:
        result = s.execute(text("UPDATE items SET qty = qty - :n WHERE name = :name AND qty >= :n"),
                           {"n": qty, "name": name})
        s.commit()
    st.cache_data.clear()   # conn.query caches with cache_data: without this the table shows old stock
    return result.rowcount == 1


@st.cache_data(ttl="1h", max_entries=100, show_spinner="Forecasting...")
def forecast(name: str, days: int, _conn=None) -> pd.DataFrame:
    """Slow, pure function. `_conn` starts with an underscore, so it isn't part of the cache key."""
    time.sleep(1)
    return pd.DataFrame({"day": range(1, days + 1), "demand": [len(name) + d % 7 for d in range(days)]})


def main() -> None:
    st.set_page_config(page_title="Inventory")
    st.title("Inventory")
    url = db_url()
    init_db(url)
    conn = st.connection("inventory", type="sql", url=url)

    items = list_items(conn, st.text_input("Search", key="search"))
    st.dataframe(items, hide_index=True, alt="Stock and price per item", column_config={
        "price": st.column_config.NumberColumn("price", format="dollar")})
    if items.empty:
        st.info("Nothing matches.")
        st.stop()

    with st.form("sell"):
        name = st.selectbox("Item", items["name"], key="item")
        qty = st.number_input("Quantity", 1, 1000, 1, key="qty")
        if st.form_submit_button("Sell"):
            if sell(conn, name, qty):
                st.session_state.flash = f"Sold {qty} x {name}"
                st.rerun()   # redraw the table above, which was built before the sale
            st.error("Not enough stock.")
    if message := st.session_state.pop("flash", None):
        st.toast(message)

    st.subheader("Cached forecast")
    days = st.slider("Days", 7, 60, 14, key="days")
    started = time.perf_counter()
    st.line_chart(forecast(name, days, _conn=conn), x="day", y="demand", alt=f"Forecast demand for {name}")
    st.caption(f"Took {time.perf_counter() - started:.3f} s. Move the slider away and back to see a cache hit.")
    if st.button("Clear forecasts"):
        forecast.clear()


if __name__ == "__main__":
    main()
