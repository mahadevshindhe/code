# Level 3 – Layout, containers and status

Topics 22–32. Lab: [`lab03_layout.py`](../labs/apps/lab03_layout.py).

---

## 22. Two ways to fill a container

```python
with st.sidebar:            # everything inside goes there
    st.header("Filters")

left, right = st.columns(2)
left.metric("Users", 120)   # or call methods on the container
```

A container keeps its place on the page. You can write to it later in the script.

---

## 23. Sidebar and bottom

- `st.sidebar`: navigation and filters. Users can collapse it.
- `st.bottom`: content pinned to the bottom of the page, such as an action bar. `st.chat_input` goes there by default.

---

## 24. Columns, grids and rows

| Need | Use |
|---|---|
| fixed split, exact ratios | `st.columns([2, 1])` |
| repeated tiles that reflow | `with st.grid(3):` |
| toolbar of natural-width items | `st.container(horizontal=True)` |

```python
with st.container(horizontal=True, vertical_alignment="bottom"):
    st.text_input("Search")
    st.button("Go")
```

`vertical_alignment="bottom"` lines a button up with labelled inputs.

**Pitfalls.** Columns stack on phones. Don't rely on left/right in text such as "use the table on the left".

---

## 25. Containers and cards

- `st.container(border=True)`: simple grouping. `height=300` makes it scroll.
- `st.card("Title", icon=..., caption=...)`: a titled dashboard panel (new in 1.69).
- `st.space("medium")` adds a gap, `st.divider()` a line.

---

## 26. Tabs, expanders, popovers

```python
overview, details = st.tabs(["Overview", "Details"])
with overview:
    st.write("...")
```

**Pitfalls. All bodies run on every rerun, even hidden ones.** An expensive query in a closed expander still costs time. Track the state and check it:

```python
section = st.expander("Slow report", on_change="rerun")
if section.open:
    section.write(build_report())
```

The same `on_change="rerun"` and `.open` work for tabs and popovers.

---

## 27. Dialogs

```python
@st.dialog("Edit settings")
def edit(item):
    name = st.text_input("Name", item.name)
    if st.button("Save"):
        save(item, name)
        st.rerun()          # a full rerun closes the dialog

if st.button("Edit"):
    edit(item)
```

A dialog is a fragment (topic 41): widgets inside it rerun only the dialog. Only one can be open at a time. `position="right"` turns it into a drawer. `on_dismiss` reacts to the user closing it.

**Pitfalls.** Without `st.rerun()` after saving, the dialog stays open and the page behind it shows old data. Try it: it's a lab03 experiment.

---

## 28. Metrics

```python
st.metric("Errors", 3, -2, delta_color="inverse", border=True)   # fewer is better: green
st.metric("Revenue", 1234.5, format="dollar", chart_data=[1, 3, 2, 5])
```

`format="dollar"` groups digits by the viewer's locale: the same value shows as `$1,23,115.39` in an Indian locale and `$123,115.39` in a US one.

---

## 29. Messages

`st.success`, `st.info`, `st.warning`, `st.error` stay on the page; `title=` adds a headline. `st.toast` disappears after a few seconds. `st.exception(exc)` shows a traceback.

**Senior view.** Put errors users must act on in `st.error`. A toast is easily missed, and screen reader users may miss it entirely.

---

## 30. Progress

| Call | Use |
|---|---|
| `with st.spinner("Loading..."):` | unknown duration |
| `bar = st.progress(0.0)` | known fraction; takes 0.0–1.0 or 0–100 |
| `with st.status("Working...") as s:` | several steps, with a log inside |

```python
with st.status("Running checks...") as status:
    st.write("Validating")
    status.update(label="Done", state="complete", expanded=False)
```

**Pitfalls.** `st.progress(1)` is 1%, `st.progress(1.0)` is 100%. The type decides.

---

## 31. Skeletons and fast first paint

Elements reach the browser as the script runs. Draw the cheap parts (titles, filters) first and slow ones last. A skeleton reserves the space:

```python
with st.skeleton(height=300):
    st.line_chart(load_slow_data())
```

---

## 32. Accessibility basics

- Give every widget a real label; hide it with `label_visibility="collapsed"` rather than passing `""`.
- Pass `alt=` to charts, tables and images. State the takeaway, not "a chart".
- Don't rely on colour alone: `st.badge("alerts off")` says it in words too.
- Use headings in order.

---

## Check yourself

1. A page is slow although its heavy report sits in a closed expander. Why, and what's the fix?
2. When do you pick `st.grid` over `st.columns`?
3. Why does a dialog's save button usually end with `st.rerun()`?
4. What does `st.progress(1)` show?
5. Which message type fits "payment failed", and why not a toast?
