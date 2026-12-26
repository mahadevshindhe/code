"""Lab 09 - Custom component and parallel fragments (docs Level 9, topics 84-95).

Run: streamlit run apps/lab09_production.py
"""
import time

import streamlit as st

# Registered once at import level. Data reaches the browser through `data`, never by formatting
# it into the HTML string, which would let users inject scripts.
_counter = st.components.v2.component(
    "lab_counter",
    html="<button id='dec' aria-label='decrease'>-</button> <output id='n'></output> "
         "<button id='inc' aria-label='increase'>+</button>",
    css="button { background: var(--st-primary-color); color: white; border: 0; padding: .3rem .8rem; }"
        "output { color: var(--st-text-color); font-family: var(--st-font); padding: 0 .6rem; }",
    js="""
export default function ({ data, parentElement, setStateValue }) {
  const out = parentElement.querySelector("#n");
  out.textContent = data.value;
  const move = (d) => () => setStateValue("value", Math.min(data.max, Math.max(0, data.value + d)));
  parentElement.querySelector("#dec").onclick = move(-1);
  parentElement.querySelector("#inc").onclick = move(1);
}""",
)


def clamp_count(value: object, maximum: int) -> int:
    """The browser can send anything, so check it before use."""
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return 0
    return int(min(max(value, 0), maximum))


def counter(maximum: int, key: str) -> int:
    """Typed wrapper: callers don't need to know it's a component."""
    state = st.session_state.get(key) or {}
    current = clamp_count(state.get("value"), maximum)
    result = _counter(key=key, data={"value": current, "max": maximum},
                      default={"value": 0}, on_value_change=lambda: None)
    return clamp_count(result.value, maximum)


def slow_panel(name: str, seconds: float) -> None:
    time.sleep(seconds)   # stands in for a query or an API call
    st.metric(name, "ready")


@st.fragment(parallel=True)
def parallel_panel(name: str, seconds: float) -> None:
    slow_panel(name, seconds)


def main() -> None:
    st.set_page_config(page_title="Production lab")
    st.title("Production patterns")
    st.header("Custom component")
    st.write("Python received:", counter(5, key="count"))

    st.header("Parallel fragments")
    parallel = st.toggle("Run panels in parallel", True, key="parallel")
    seconds = st.slider("Seconds per panel", 0.0, 2.0, 0.5, key="seconds")
    panel = parallel_panel if parallel else slow_panel
    for name in ("Sales", "Stock", "Orders"):
        panel(name, seconds)


if __name__ == "__main__":
    main()
