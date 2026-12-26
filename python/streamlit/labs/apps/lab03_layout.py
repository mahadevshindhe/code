"""Lab 03 - Settings panel: layout, containers and status (docs Level 3, topics 22-32).

Run: streamlit run apps/lab03_layout.py
"""
import time

import streamlit as st

DEFAULTS = {"name": "Untitled", "alerts": True}


def save_settings() -> None:
    """Callback: runs before the rerun, so the page below already shows the new values."""
    st.session_state.settings = {
        "name": st.session_state.dlg_name.strip() or DEFAULTS["name"],
        "alerts": st.session_state.dlg_alerts,
    }


@st.dialog("Edit settings", icon=":material/settings:")
def edit_settings() -> None:
    current = st.session_state.settings
    st.text_input("Project name", current["name"], key="dlg_name")
    st.toggle("Email alerts", current["alerts"], key="dlg_alerts")
    if st.button("Save", type="primary", on_click=save_settings, key="dlg_save"):
        st.rerun()   # a dialog reruns alone, like a fragment: a full rerun closes it


def run_checks(delay: float) -> None:
    with st.status("Running checks...", expanded=True) as status:
        bar = st.progress(0.0)
        steps = ["Load config", "Validate", "Publish"]
        for i, step in enumerate(steps, start=1):
            time.sleep(delay)
            st.write(f":material/check: {step}")
            bar.progress(i / len(steps))
        status.update(label="All checks passed", state="complete", expanded=False)
    st.toast("Checks finished", icon=":material/done_all:")


def main() -> None:
    st.set_page_config(page_title="Settings panel", layout="wide")
    st.session_state.setdefault("settings", dict(DEFAULTS))
    settings = st.session_state.settings

    with st.sidebar:
        st.header("Controls")
        delay = st.slider("Step delay (s)", 0.0, 1.0, 0.2, key="delay")
        run = st.button("Run checks", key="run_checks")

    st.title(settings["name"])
    # a horizontal container is a toolbar: items take their natural width
    with st.container(horizontal=True, vertical_alignment="center"):
        if st.button("Edit settings", icon=":material/edit:", key="edit"):
            edit_settings()
        with st.popover("Help"):
            st.write("Settings live in session state, so a browser refresh resets them.")
        st.badge("alerts on" if settings["alerts"] else "alerts off",
                 color="green" if settings["alerts"] else "gray")

    if run:
        run_checks(delay)

    overview, messages, details = st.tabs(["Overview", "Messages", "Details"])

    with overview:
        with st.grid(3):   # reflows to fewer columns on narrow screens
            for label, value, delta in [("Users", 1204, 38), ("Errors", 3, -2), ("Latency", "82 ms", "-4 ms")]:
                st.metric(label, value, delta, border=True,
                          delta_color="normal" if label == "Users" else "inverse")
        wide, narrow = st.columns([2, 1], vertical_alignment="bottom")
        with wide.card("Traffic", icon=":material/show_chart:", caption="Last 7 days"):
            st.line_chart([3, 5, 4, 8, 7, 9, 12], height=160, alt="Traffic rose from 3 to 12 over the week")
        narrow.write("`st.columns([2, 1])` makes the first column twice as wide.")

    with messages:
        st.success("Saved")
        st.info("FYI")
        st.warning("Careful")
        st.error("Failed")
        try:
            {}["missing"]
        except KeyError as exc:
            st.exception(exc)   # shows a traceback without stopping the app

    with details:
        section = st.expander("Slow report", on_change="rerun", key="report")
        if section.open:        # without on_change, the body runs even while collapsed
            with section, st.skeleton(height=60):
                time.sleep(delay)
                st.write("Report built only when opened.")

    st.bottom.caption("st.bottom pins content to the bottom of the page.")


if __name__ == "__main__":
    main()
