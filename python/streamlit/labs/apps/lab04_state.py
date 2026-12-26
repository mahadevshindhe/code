"""Lab 04 - Todo list and signup wizard: state and execution flow (docs Level 4, topics 33-44).

Run: streamlit run apps/lab04_state.py
"""
import datetime as dt

import streamlit as st

FILTERS = ["All", "Open", "Done"]


# --- todo: pure logic, then callbacks ------------------------------------------
def visible(todos: list[dict], status: str) -> list[dict]:
    if status == "All":
        return todos
    return [t for t in todos if t["done"] == (status == "Done")]


def add_todo() -> None:
    text = st.session_state.new_todo.strip()
    if text:
        todos = st.session_state.todos
        # ids, not list positions, key the widgets: positions shift when an item is deleted
        todos.append({"id": st.session_state.next_id, "text": text, "done": False})
        st.session_state.next_id += 1
    st.session_state.new_todo = ""   # allowed here; after the widget is drawn it raises


def toggle_todo(todo_id: int) -> None:
    for todo in st.session_state.todos:
        if todo["id"] == todo_id:
            todo["done"] = st.session_state[f"done_{todo_id}"]


def delete_todo(todo_id: int) -> None:
    st.session_state.todos = [t for t in st.session_state.todos if t["id"] != todo_id]


def todo_page() -> None:
    st.session_state.setdefault("todos", [])
    st.session_state.setdefault("next_id", 1)

    st.text_input("New todo", key="new_todo", on_change=add_todo, placeholder="Press Enter to add")
    # bind: the filter lives in the URL (?status=Done), so it survives refresh and can be shared
    status = st.segmented_control("Show", FILTERS, default="All", required=True,
                                  key="status", bind="query-params")

    for todo in visible(st.session_state.todos, status):
        row = st.container(horizontal=True, vertical_alignment="center")
        row.checkbox(todo["text"], todo["done"], key=f"done_{todo['id']}",
                     on_change=toggle_todo, args=(todo["id"],))
        row.button("Delete", key=f"del_{todo['id']}", on_click=delete_todo, args=(todo["id"],))

    remaining = sum(not t["done"] for t in st.session_state.todos)
    st.caption(f"{remaining} open")


# --- wizard: a tiny state machine -----------------------------------------------
def go_to(step: int) -> None:
    st.session_state.step = step


def wizard_page() -> None:
    step = st.session_state.setdefault("step", 1)
    answers = st.session_state.setdefault("answers", {})
    st.progress(step / 3, text=f"Step {step} of 3")

    if step == 1:
        with st.form("account"):   # no rerun until submit
            name = st.text_input("Name", answers.get("name", ""))
            age = st.number_input("Age", 0, 120, answers.get("age", 18))
            if st.form_submit_button("Next"):
                if not name.strip():
                    st.error("Name is required.")
                elif age < 18:
                    st.error("You must be 18 or older.")
                else:
                    # copy out of the widgets: their own state is dropped once step 1 isn't drawn
                    answers.update(name=name.strip(), age=age)
                    go_to(2)
                    st.rerun()
    elif step == 2:
        plan = st.radio("Plan", ["Free", "Pro"], key="plan", persist_state="page")
        with st.container(horizontal=True):
            st.button("Back", on_click=go_to, args=(1,))
            if st.button("Finish", type="primary"):
                answers["plan"] = plan
                go_to(3)
                st.rerun()
    else:
        st.success(f"Welcome, {answers['name']}! Plan: {answers['plan']}")
        st.button("Start again", on_click=go_to, args=(1,))


# --- fragment: reruns alone -------------------------------------------------------
@st.fragment(run_every="1s")
def clock() -> None:
    st.session_state.ticks = st.session_state.get("ticks", 0) + 1
    st.metric("Server time", dt.datetime.now().strftime("%H:%M:%S"))
    st.caption(f"Fragment runs: {st.session_state.ticks}")


def main() -> None:
    st.set_page_config(page_title="State lab")
    st.title("State and flow")
    st.session_state.full_runs = st.session_state.get("full_runs", 0) + 1
    with st.sidebar:
        clock()
        st.caption(f"Full runs: {st.session_state.full_runs}")   # stays still while the clock ticks

    page = st.segmented_control("Example", ["Todo", "Wizard"], default="Todo", required=True, key="page")
    if page == "Todo":
        todo_page()
        st.stop()   # nothing below runs
    wizard_page()


if __name__ == "__main__":
    main()
