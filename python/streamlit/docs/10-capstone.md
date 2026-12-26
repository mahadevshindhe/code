# Level 10 – Capstone: expense tracker

Topics 96–102. Lab: [`lab10_expenses/`](../labs/apps/lab10_expenses/app.py).

---

## 96. What it does

Add expenses by form or CSV, see them per month, set budgets, delete with confirmation, and export.

```bash
cd labs
streamlit run apps/lab10_expenses/app.py
```

To import, try a file like this:

```text
date,category,note,amount
2026-01-05,Food,groceries,84.20
2026-01-07,Travel,train,32.00
2026-13-01,Fun,bad date,10
```

The third row is reported and skipped.

---

## 97. Architecture

```text
app.py                 navigation, flash message
app_pages/*.py         UI: widgets in, elements out
expense_data.py        the seam: caching, clearing, where the database is
expense_store.py       SQLite, validation, sums (no Streamlit)
```

Each layer only calls the one below. You could put an API or a command-line tool on top of `expense_store.py` without changing it.

---

## 98. Concepts used

| Concept | Where | Topic |
|---|---|---|
| `st.navigation`, top menu | `app.py` | 65 |
| form with server-side validation | `add.py` | 39, 40 |
| preview, then write on click | `add.py` | 3, 17 |
| flash message across a page switch | `app.py`, `changed()` | 37 |
| row selection and confirm dialog | `dashboard.py` | 27, 47 |
| data editor | `budgets.py` | 48 |
| cached resource, cached data, `ttl`, clearing | `expense_data.py` | 57–61 |
| guard with `st.stop()` | `dashboard.py` | 37 |
| tests at two levels | `test_lab10_expenses.py` | 84–87 |

---

## 99. Decisions worth copying

- **Money is integer cents.** `0.1 + 0.2 != 0.3` in floats. The app parses text with `Decimal`, stores cents, and divides only to display.
- **The amount is a text field.** `st.number_input` returns a float, and rounding would hide a typo like `1.005`.
- **One SQLite connection per call.** Streamlit runs scripts in different threads, and SQLite connections belong to one thread by default.
- **A batch import is one transaction.** Either all valid rows are saved or none.
- **Each month's table has its own key**, so a selection made in January can't delete a row in February.

---

## 100. Known limits

- One shared ledger: no login, no per-user data.
- SQLite on local disk: one server only.
- No undo after deleting.
- Importing the same file twice creates duplicates.

---

## 101. Extend it

Write the test first, then the feature.

1. Edit an expense in a dialog.
2. Detect duplicate rows on import, and ask.
3. Recurring expenses.
4. Compare this month with the last in `st.metric(delta=...)`.
5. Add login (topic 67) and a `user_id` column. Which cache keys must change?
6. Move to PostgreSQL with `st.connection`. Which files change?
7. Deploy it with the Dockerfile from topic 93.

---

## 102. Interview questions

1. Explain the rerun model. What are its costs, and which tools reduce them?
2. `cache_data` or `cache_resource` for a DataFrame, a database pool, a tokenizer?
3. A user reports seeing another user's data. List three places to look.
4. An app is slow on every click. How do you find out why?
5. Fragment, form, callback, `on_change="ignore"`: when each?
6. How would you test an app that calls an LLM?
7. How do you run Streamlit on three replicas?
8. When would you advise against Streamlit?

**Pointers.** 1: topics 3, 57, 41. 2: data; resource; resource. 3: global cache without the user in its key, module-level variables, `cache_resource` holding per-user objects. 4: topic 89. 5: topics 36, 39, 41, 21. 6: replace the client with a generator, as in lab08. 7: topic 94. 8: topic 1.
