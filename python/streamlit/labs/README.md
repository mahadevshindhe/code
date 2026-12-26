# Streamlit — Coding Labs

Hands-on labs for the 102 topics in [`../docs`](../docs/README.md). Each lab is a finished app in `apps/`, plus a pytest file in `tests/` that states what "correct" means. The tests are the exercises.

## Setup

Python **3.12+**.

```bash
cd labs
python -m venv .venv && . .venv/bin/activate      # Windows: .venv\Scripts\activate
pip install -e ".[dev]"
streamlit run apps/lab01_foundations.py            # open an app
pytest                                             # 97 tests, 1-2 minutes
pytest tests/test_lab04_state.py -k Wizard         # part of one lab
```

The first run is slower while Python compiles the libraries. No API keys or accounts are needed.

## How to work through a lab

1. Read the docs level, then run the app and click through it.
2. Read the test file: each test is one requirement.
3. Empty the function bodies in the app (start with the small functions, then the UI) and rebuild them until the tests pass.
4. Compare with the reference: commit the labs first, then `git diff` shows your changes and `git checkout -- <file>` restores the original.
5. Do the "break it" experiments.

## Labs

| Lab | Topics | App (`apps/...`) | What the tests prove |
|---|---|---|---|
| 01 Foundations | 1–10 | `lab01_foundations.py` | locals reset while session state survives; a placeholder filled by later code; `st.write` and magic choose by type |
| 02 Widgets | 11–21 | `lab02_widgets.py` | conversions; options that depend on another widget; uploads; empty, binary and broken files give a message, not a crash |
| 03 Layout | 22–32 | `lab03_layout.py` | a dialog saves and closes; status and progress finish; a closed expander skips its slow body; elements land in the right container |
| 04 State | 33–44 | `lab04_state.py` | callbacks; stable keys after a delete; filter read from the URL; wizard validation; values that survive hidden steps |
| 05 Data | 45–55 | `lab05_data.py` | cached frames are copies; filters reach every view; paging resets; an empty result stops early; edited data is checked |
| 06 Caching | 56–64 | `lab06_caching.py` | hit, miss, `_ignored` argument, `clear()`; stale table avoided after a write; no overselling; no SQL injection |
| 07 Multipage | 65–74 | `lab07_multipage/app.py` | roles; unregistered pages can't be opened; pages guard themselves; logout clears state; real identity beats the demo role |
| 08 Chat | 75–83 | `lab08_chat.py` | streaming; history replay; a failed model call leaves valid history; feedback; attachments |
| 09 Production | 84–95 | `lab09_production.py`, `lab09_server.py` | component values are validated; parallel fragments overlap; `/healthz` answers on a real server |
| 10 Capstone | 96–102 | `lab10_expenses/app.py` | exact money; bad CSV lines reported; rollback; upload previews before writing; delete asks first; budgets round-trip |

Labs 06 and 10 create `inventory.db` and `expenses.db` next to their code. Delete the file to start over.

**Lab 07's login is a demo**: anyone can pick any role. Topic 67 shows how to configure real login.

## Break-it experiments

Each was run, and fails as described.

| Lab | Change | Expected |
|---|---|---|
| 01 | `st.session_state.setdefault("runs", 0)` → `st.session_state.runs = 0` | the counter sticks at 1 |
| 02 | remove `UnicodeDecodeError` from the `except` | the binary upload crashes the app |
| 03 | replace `st.rerun()` in the dialog with `pass` | the title stays "Untitled": only the dialog reran |
| 03 | remove `on_change="rerun"` from the expander | `.open` is always `None`, so the report never appears |
| 04 | remove `persist_state="page"` | the wizard forgets the plan |
| 04 | set `st.session_state.new_todo = ""` after the text input | "cannot be modified after the widget... is instantiated" |
| 05 | `@st.cache_data` → `@st.cache_resource` on `load_sales` | one caller's edit changes everyone's data |
| 06 | remove `st.cache_data.clear()` from `sell` | the table still shows the old stock |
| 06 | rename `_conn` to `conn_` everywhere | "Cannot hash argument" |
| 07 | remove `require("admin")` from `admin.py` | a viewer sees the page when it's opened directly |
| 08 | remove `messages.pop()` | history ends with an unanswered user message |
| 09 | remove `(parallel=True)` | 3 s instead of about 1 s |
| 10 | replace `_expenses.clear()` with `pass` | the new expense doesn't appear |
| 10 | import on upload, without the button | rows are written before you confirm |

## Findings from building these labs (Streamlit 1.69.0, Python 3.12, Windows)

- **`st.pagination` goes back to page 1 by itself when its page count changes.** We first added a changing `key` for that, and the experiment showed it wasn't needed.
- **A cache can't see writes made by other programs.** Rows added straight to lab 10's database stayed invisible until its cache was cleared, so it now has a `ttl` as well.
- **`bind="query-params"` writes the URL in the browser.** `AppTest` can test reading the URL, not writing it.
- **`AppTest` reports raw values.** `st.metric(..., 12.5, format="dollar")` has the value `"12.5"`; the browser adds the `$`.
- **The first import of the libraries took over 20 seconds** on a fresh environment, longer than `AppTest`'s default 3-second timeout. `conftest.py` handles it.
