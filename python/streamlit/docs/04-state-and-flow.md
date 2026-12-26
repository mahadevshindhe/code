# Level 4 – State and execution flow

Topics 33–44. Lab: [`lab04_state.py`](../labs/apps/lab04_state.py).

---

## 33. Session state

`st.session_state` is a dict-like store that survives reruns, one per session.

```python
st.session_state.setdefault("count", 0)
if st.button("Add"):
    st.session_state.count += 1
```

| Survives | Local variable | Session state | Widget value |
|---|---|---|---|
| a rerun | no | yes | yes, while drawn |
| widget hidden for a run | – | yes | no (topic 35) |
| page switch | no | yes | no (topic 35) |
| browser refresh | no | no | no (yes with `bind`) |
| server restart | no | no | no (yes with `bind`) |

Anything that must outlive the session belongs in a database.

---

## 34. Widgets and session state

A widget with `key="name"` *is* `st.session_state.name`. Set a starting value either way, not both:

```python
st.session_state.setdefault("size", 10)
st.slider("Size", 0, 100, key="size")
```

**Pitfalls.** You can't assign to a widget's key after the widget is drawn in the same run:

```text
`st.session_state['new_todo']` cannot be modified after the widget with that key is instantiated
```

Change it in a callback, which runs before the script.

---

## 35. When widget values disappear

If a widget isn't drawn in a run, its state is deleted. Wizards and multipage apps hit this. Three fixes:

| Fix | Use when |
|---|---|
| `persist_state="page"` | the widget is hidden and shown on one page |
| `persist_state="session"` | the value must survive page switches |
| copy to your own key on submit | you want a committed value, separate from the draft |

Lab04's wizard uses the first for the plan and the third for name and age.

---

## 36. Callbacks

```python
def delete(todo_id):
    st.session_state.todos = [t for t in st.session_state.todos if t["id"] != todo_id]

st.button("Delete", on_click=delete, args=(todo["id"],))
```

Order of events: widget values update → **callback runs** → script runs from the top. So a callback can change state that the script has already "passed", and can set widget keys.

**Senior view.** `if st.button(): ...` is fine when the result appears below it. Use a callback when the click changes something drawn *above* it.

**Pitfalls.** Elements written inside a callback appear at the top of the page. Change state there and draw in the script.

---

## 37. `st.rerun` and `st.stop`

- `st.rerun()` abandons this run and starts again. `scope="fragment"` limits it to the current fragment.
- `st.stop()` ends the run here. It suits guards: no login, no data, nothing more to show.

**Pitfalls.**
- An unconditional `st.rerun()` loops forever.
- A message drawn just before `st.rerun()` is never seen. Save it and show it in the next run, as labs 06 and 10 do:

```python
st.session_state.flash = "Saved"
st.rerun()
# near the top of the script
if message := st.session_state.pop("flash", None):
    st.toast(message)
```

- Both work by raising a special exception. It derives from `BaseException`, so `except Exception` doesn't catch it, but a bare `except:` does.

---

## 38. State machines

Store the step, and let the script draw it:

```python
step = st.session_state.setdefault("step", 1)
if step == 1:
    ...
elif step == 2:
    ...
```

Change `step` in callbacks. This replaces nested buttons (topic 12).

---

## 39. Forms

```python
with st.form("signup"):
    name = st.text_input("Name")
    age = st.number_input("Age", 0, 120)
    if st.form_submit_button("Next"):
        ...
```

Widgets in a form don't trigger reruns. All values arrive together on submit.

- `clear_on_submit=True` resets the fields. Avoid it when validation can fail: the user loses their input.
- Regular `st.button` isn't allowed inside a form. Only submit buttons can have callbacks.
- Fields can't depend on each other live, because nothing reruns until submit.

---

## 40. Validation

Validate in Python on submit, show errors next to the form, and keep the user's input. Lab04 checks name and age, and only moves on when both pass.

---

## 41. Fragments

A fragment reruns alone when a widget inside it changes.

```python
@st.fragment
def filters_and_chart():
    n = st.slider("Points", 10, 500)
    st.line_chart(data[:n])
```

- Its return value is ignored on fragment reruns. Share results through session state.
- `st.rerun()` inside it reruns the whole app; `st.rerun(scope="fragment")` only the fragment.
- It can read values from outside, but they're those of the last full run.

---

## 42. Timers

```python
@st.fragment(run_every="5s")
def live():
    st.metric("Queue", queue_length())
```

In lab04 the clock fragment had run 7 times after 2 full runs. To refresh the whole page, use `st.set_page_config(run_every="1m")`.

**Pitfalls.** Don't write `while True:` or `time.sleep(5); st.rerun()`. They keep the script busy and make the app feel stuck.

---

## 43. State in the URL

```python
st.segmented_control("Show", ["All", "Open", "Done"], default="All", required=True,
                     key="status", bind="query-params")      # ?status=Open
```

`bind` syncs both ways, survives refresh and makes the view shareable. For values without a widget, use `st.query_params["id"]`. Values are always strings.

**Pitfalls.** Users can edit the URL. Treat every query parameter as untrusted, and never put secrets in it.

---

## 44. Concurrency within a session

If the user interacts while a run is in progress, Streamlit stops that run at its next `st.` call and starts a new one. Code between two `st.` calls isn't interrupted, but a multi-step write with `st.` calls in between can be cut in half. Do the write in one function or one transaction, with no `st.` calls inside.

Session state isn't shared between users. A module-level list in an imported module *is*. That's a classic data leak.

---

## Check yourself

1. In what order do these happen: script, callback, widget value update?
2. Step 2 of your wizard forgets step 1. Give two fixes.
3. Why does a success message before `st.rerun()` never show?
4. When is a fragment better than a form?
5. What's wrong with a global `users = []` in an imported module?
