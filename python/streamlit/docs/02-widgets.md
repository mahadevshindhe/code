# Level 2 – Widgets

Topics 11–21. Lab: [`lab02_widgets.py`](../labs/apps/lab02_widgets.py).

---

## 11. How a widget works

A widget call draws a control and returns its current value. On the first run that's the default. After the user changes it, the script reruns and the same call returns the new value.

Most widgets share these parameters:

| Parameter | Purpose |
|---|---|
| `label` | always give a real one; hide it with `label_visibility="collapsed"` |
| `key` | a stable name; also exposes the value as `st.session_state[key]` |
| `help` | tooltip |
| `disabled` | greyed out |
| `on_change`, `args`, `kwargs` | callback (topic 36), or `"ignore"` to skip the rerun |
| `bind="query-params"` | sync with the URL (topic 43) |
| `persist_state` | keep the value while the widget is hidden (topic 35) |

---

## 12. Buttons

```python
if st.button("Save", type="primary", icon=":material/save:"):
    save()
```

`st.button` returns `True` **for one run only**: the run its click caused. On the next interaction it's `False` again.

| Call | Behaviour |
|---|---|
| `st.button` | one action |
| `st.download_button` | sends data to the browser |
| `st.link_button` | opens a URL |
| `st.menu_button` | a dropdown of one-shot actions; returns the choice once |
| `st.form_submit_button` | submits a form (topic 39) |

**Pitfalls.** The nested-button trap: a button inside `if st.button(...)` vanishes when clicked, because the outer button is `False` on the next run. Store "opened" in session state instead.

---

## 13. Choosing one or several options

| Need | Use |
|---|---|
| on/off | `st.checkbox`, `st.toggle` |
| one of 2–5 | `st.segmented_control`, `st.radio` (when captions help) |
| several of 2–5 | `st.pills(selection_mode="multi")` |
| one of many | `st.selectbox` (searchable) |
| several of many | `st.multiselect` |
| an ordered scale | `st.select_slider` |
| a rating | `st.feedback("thumbs" / "faces" / "stars")` |

```python
st.selectbox("City", cities, format_func=lambda c: c.name)   # show names, get objects back
st.selectbox("Tag", tags, accept_new_options=True)           # users may add their own
st.segmented_control("View", ["Day", "Week"], default="Day", required=True)
```

Without `required=True`, `st.segmented_control` and single-choice `st.pills` can be deselected and then return `None`.

---

## 14. Numbers

```python
st.number_input("Quantity", min_value=1, max_value=100, value=1)   # ints in, int out
st.slider("Age", 0, 100, (20, 40))                                 # a tuple makes a range
```

All of `min_value`, `max_value`, `value` and `step` must have the same type. Mixing `1` and `1.0` raises an error.

---

## 15. Text

```python
st.text_input("Email", type="email")                # also "password", "url", "search"
st.text_input("Code", validate=(r"^\d{4}$", "Four digits"))
st.text_input("Search", live=True)                  # commits while typing, after a short pause
st.text_area("Notes", max_chars=500)
```

By default text commits on Enter or when the field loses focus.

**Pitfalls.** `validate` and `required` run in the browser and can be bypassed. Check again in Python before you trust the value.

---

## 16. Dates and times

`st.date_input` returns a `date`, `st.time_input` a `time`, `st.datetime_input` a `datetime`. Pass `None` as the value to start empty.

```python
picked = st.date_input("Trip", (start, end))
if len(picked) == 2:          # a range has one date until the user clicks the second
    begin, finish = picked
```

**Pitfalls.** "Today" is the *server's* today. Use `st.context.timezone` when the user's zone matters.

---

## 17. File uploads

```python
upload = st.file_uploader("CSV", type="csv", max_upload_size=5)   # MB
if upload:
    df = pd.read_csv(upload)
```

The result behaves like an open binary file with `.name`, `.size` and `.type`. It's held in server memory, not on disk, and dropped when the user removes it or the session ends.

- `accept_multiple_files=True` returns a list; `"directory"` accepts a folder.
- The global limit is `server.maxUploadSize` (200 MB by default).

**Pitfalls.**
- `type="csv"` only checks the extension. Parse inside `try` (lab02 handles empty, binary and broken files).
- Reading a file twice returns nothing the second time. Use `getvalue()`, or `seek(0)`.
- Never use `upload.name` to build a path on the server.

---

## 18. Downloads

```python
st.download_button("Download", df.to_csv(index=False), "data.csv", "text/csv", on_click="ignore")
```

By default a click also reruns the app. `on_click="ignore"` skips that. The data is built on **every** run, so for expensive files pass a function as `data`: it's called only on click.

---

## 19. Camera, microphone and colour

`st.camera_input` and `st.audio_input` return an uploaded file (JPEG, WAV). Browsers allow them only on HTTPS or localhost, after the user consents. `st.color_picker` returns a hex string.

---

## 20. Widget identity

Streamlit has to decide whether a widget in this run is the same one as in the last run. Without a key, identity comes from the widget type and its parameters (label, options, default...).

- Two identical widgets without keys raise `StreamlitDuplicateElementId`. Give each a `key`.
- Changing a parameter can create a *new* widget, which resets it to its default.
- In loops, build keys from a stable ID: `key=f"del_{todo['id']}"`, not from the position.

Lab02 uses this on purpose: `key=f"from_{kind}"` gives each unit kind its own widget.

---

## 21. Rerun or not

`on_change="ignore"` lets the user change a widget without a rerun. Python sees the value on the next rerun, triggered by something else.

```python
city = st.selectbox("City", cities, on_change="ignore")
if st.button("Search"):
    results = search(city)
```

**Senior view.** Use a form to batch a group of inputs. Use `"ignore"` when some inputs must stay live (dependent options) and others needn't.

---

## Check yourself

1. Why does a button inside another button's `if` block never work?
2. When does a widget lose its value although the user did nothing to it?
3. What can `st.date_input` return while the user is picking a range?
4. Which upload checks happen in the browser, and which are your job?
5. When would you pass a function as `data` to `st.download_button`?
