"""Lab 05 - Sales explorer: tables, editing and charts (docs Level 5, topics 45-55).

Run: streamlit run apps/lab05_data.py
"""
import altair as alt
import numpy as np
import pandas as pd
import streamlit as st

REGIONS = {"North": (59.33, 18.07), "South": (41.39, 2.17), "West": (51.51, -0.13)}
PAGE_SIZE = 10


@st.cache_data
def load_sales(days: int = 90, seed: int = 7) -> pd.DataFrame:
    """Synthetic but repeatable: one row per day and region."""
    rng = np.random.default_rng(seed)
    index = pd.MultiIndex.from_product(
        [pd.date_range("2026-01-01", periods=days), REGIONS], names=["date", "region"])
    df = index.to_frame(index=False)
    df["units"] = rng.integers(5, 60, len(df))
    df["price"] = rng.uniform(8, 20, len(df)).round(2)
    df["revenue"] = (df["units"] * df["price"]).round(2)
    return df


def filter_sales(df: pd.DataFrame, regions: list[str], min_units: int) -> pd.DataFrame:
    return df[df["region"].isin(regions) & (df["units"] >= min_units)].reset_index(drop=True)


def by_region(df: pd.DataFrame) -> pd.DataFrame:
    return df.groupby("region", as_index=False).agg(
        revenue=("revenue", "sum"), units=("units", "sum"), trend=("revenue", list))


def page_of(df: pd.DataFrame, page: int, size: int = PAGE_SIZE) -> pd.DataFrame:
    return df.iloc[(page - 1) * size: page * size]


def target_errors(targets: pd.DataFrame) -> list[str]:
    """Column config guides the user; the server still checks what comes back."""
    errors = []
    if targets["region"].isna().any() or targets["region"].duplicated().any():
        errors.append("Each region must appear once.")
    if (targets["target"].fillna(-1) < 0).any():
        errors.append("Targets must be zero or more.")
    return errors


def tables(df: pd.DataFrame) -> None:
    st.subheader("Summary")
    event = st.dataframe(
        by_region(df), hide_index=True, key="summary", alt="Revenue and units per region",
        on_select="rerun", selection_mode="single-row",
        column_config={
            "region": "Region",
            "revenue": st.column_config.NumberColumn("Revenue", format="dollar"),
            "units": st.column_config.ProgressColumn("Units", format="%d", min_value=0,
                                                     max_value=int(df["units"].sum())),
            "trend": st.column_config.LineChartColumn("Daily revenue"),
        })
    if event.selection.rows:   # positions in the frame passed in, even if the user sorted it
        st.info(f"Selected: {by_region(df).iloc[event.selection.rows[0]]['region']}")

    st.subheader("Rows")
    pages = max(1, -(-len(df) // PAGE_SIZE))   # ceiling division
    page = st.pagination(pages, key="rows_page")   # goes back to page 1 when the page count changes
    rows = page_of(df, page)
    st.table(rows.assign(date=rows["date"].dt.date), hide_index=True, alt="Sales rows")

    st.subheader("Targets")
    start = pd.DataFrame({"region": list(REGIONS), "target": [30_000.0] * len(REGIONS)})
    edited = st.data_editor(
        start, num_rows="dynamic", hide_index=True, key="targets", alt="Editable revenue targets",
        column_config={
            "region": st.column_config.SelectboxColumn("Region", options=list(REGIONS), required=True),
            "target": st.column_config.NumberColumn("Target", min_value=0, format="dollar"),
        })
    for error in target_errors(edited):
        st.error(error)


def charts(df: pd.DataFrame) -> None:
    daily = df.pivot_table(index="date", columns="region", values="revenue", aggfunc="sum")
    st.subheader("Built-in charts")
    st.line_chart(daily, y_label="Revenue", alt="Daily revenue per region")
    st.area_chart(daily, alt="Daily revenue, stacked by region")
    left, right = st.columns(2)
    left.bar_chart(by_region(df), x="region", y="revenue", horizontal=True, alt="Total revenue per region")
    right.scatter_chart(df, x="price", y="units", color="region", alt="Units sold against price")

    st.subheader("Altair, with a selection sent back to Python")
    pick = alt.selection_point(name="pick", fields=["region"])
    chart = alt.Chart(by_region(df)).mark_bar().encode(
        x="region:N", y="revenue:Q", opacity=alt.condition(pick, alt.value(1), alt.value(0.4)),
    ).add_params(pick)
    event = st.altair_chart(chart, on_select="rerun", key="region_chart",
                            alt="Revenue per region; click a bar to select it")
    st.write("Selection:", event.selection)

    st.subheader("ECharts")
    st.echarts_chart({
        "tooltip": {},
        "series": [{"type": "pie", "radius": ["40%", "70%"], "data": [
            {"name": r.region, "value": round(r.revenue, 2)} for r in by_region(df).itertuples()]}],
    }, alt="Revenue share by region")

    st.subheader("Map and diagrams")
    places = pd.DataFrame([{"lat": lat, "lon": lon} for lat, lon in REGIONS.values()])
    st.map(places, size=60_000, height=300, alt="Sales region locations")
    st.mermaid_chart("flowchart LR\n  CSV --> Clean --> Chart", alt="CSV is cleaned, then charted")
    st.graphviz_chart("digraph { rankdir=LR; CSV -> Clean -> Chart }", alt="CSV is cleaned, then charted")


def main() -> None:
    st.set_page_config(page_title="Sales explorer", layout="wide")
    st.title("Sales explorer")
    sales = load_sales()
    with st.sidebar:
        regions = st.multiselect("Regions", list(REGIONS), list(REGIONS), key="regions")
        min_units = st.slider("Minimum units", 0, 60, 0, key="min_units")
    df = filter_sales(sales, regions, min_units)
    if df.empty:
        st.warning("No rows match these filters.")
        st.stop()

    with st.container(horizontal=True):
        st.metric("Revenue", float(df["revenue"].sum()), format="dollar")
        st.metric("Units", int(df["units"].sum()))
        st.metric("Rows", len(df))
    table_tab, chart_tab = st.tabs(["Tables", "Charts"])
    with table_tab:
        tables(df)
    with chart_tab:
        charts(df)


if __name__ == "__main__":
    main()
