"""Lab 02 - Unit converter, file inspector and widget gallery (docs Level 2, topics 11-21).

Run: streamlit run apps/lab02_widgets.py
"""
import datetime as dt
import io

import pandas as pd
import streamlit as st

# value in base unit = value * factor + offset
UNITS = {
    "Length": {"m": (1, 0), "km": (1000, 0), "mile": (1609.344, 0), "ft": (0.3048, 0)},
    "Temperature": {"C": (1, 0), "F": (5 / 9, -160 / 9), "K": (1, -273.15)},
}


def convert(value: float, kind: str, source: str, target: str) -> float:
    factor, offset = UNITS[kind][source]
    base = value * factor + offset
    factor, offset = UNITS[kind][target]
    return (base - offset) / factor


def profile(df: pd.DataFrame) -> pd.DataFrame:
    """One row per column: type, missing values, distinct values."""
    return pd.DataFrame({
        "column": df.columns.astype(str),
        "type": [str(t) for t in df.dtypes],
        "missing": df.isna().sum().to_numpy(),
        "distinct": df.nunique().to_numpy(),
    })


def converter() -> None:
    st.header("Unit converter")
    kind = st.segmented_control("Kind", list(UNITS), default="Length", required=True, key="kind")
    units = list(UNITS[kind])
    value = st.number_input("Value", value=1.0, key="value")
    # the options change with `kind`, so the key does too: each kind keeps its own widget
    source = st.selectbox("From", units, key=f"from_{kind}")
    target = st.selectbox("To", units, index=1, key=f"to_{kind}")
    st.metric("Result", f"{convert(value, kind, source, target):,.4g} {target}")


def file_inspector() -> None:
    st.header("File inspector")
    upload = st.file_uploader("CSV file", type="csv", max_upload_size=5, key="csv")
    if upload is None:
        st.info("Upload a CSV to see its columns.")
        return
    try:
        df = pd.read_csv(io.BytesIO(upload.getvalue()))
    except (pd.errors.ParserError, pd.errors.EmptyDataError, UnicodeDecodeError) as exc:
        st.error(f"That isn't a readable CSV: {exc}")   # `type="csv"` only checks the file name
        return
    summary = profile(df)
    st.success(f"{upload.name}: {len(df)} rows, {len(df.columns)} columns")
    st.dataframe(summary, hide_index=True)
    st.download_button("Download profile", summary.to_csv(index=False), "profile.csv",
                       mime="text/csv", on_click="ignore")   # "ignore": no rerun needed


def gallery() -> None:
    st.header("Every other input")
    today = dt.date.today()
    values = {
        "checkbox": st.checkbox("I agree"),
        "toggle": st.toggle("Dark mode"),
        "radio": st.radio("Size", ["S", "M", "L"], horizontal=True),
        "multiselect": st.multiselect("Tags", ["python", "data", "web"], accept_new_options=True),
        "pills": st.pills("Topics", ["AI", "BI", "ETL"], selection_mode="multi"),
        "slider": st.slider("Age range", 0, 100, (20, 40)),
        "select_slider": st.select_slider("Priority", ["low", "medium", "high"]),
        "email": st.text_input("Email", type="email", placeholder="you@example.com"),
        "text_area": st.text_area("Notes", max_chars=200),
        "date_input": st.date_input("Trip", (today, today + dt.timedelta(days=7))),
        "time_input": st.time_input("Alarm", dt.time(7, 30)),
        "datetime_input": st.datetime_input("Meeting", None),
        "color_picker": st.color_picker("Colour", "#1f77b4"),
        "feedback": st.feedback("stars"),
        "menu_button": st.menu_button("Export", ["CSV", "JSON"]),
    }
    with st.expander("Camera and microphone (the browser asks for permission)"):
        values["camera"] = st.camera_input("Photo")
        values["audio"] = st.audio_input("Voice note")
    st.link_button("Widget docs", "https://docs.streamlit.io/develop/api-reference/widgets")
    st.write("Return values:", {k: repr(v) for k, v in values.items()})


def main() -> None:
    st.set_page_config(page_title="Widgets lab")
    st.title("Widgets")
    converter()
    file_inspector()
    gallery()


if __name__ == "__main__":   # true under `streamlit run`; false when tests import `convert`
    main()
