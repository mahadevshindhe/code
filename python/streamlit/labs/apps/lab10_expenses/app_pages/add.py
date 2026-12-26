import streamlit as st
from expense_data import changed, store
from expense_store import CATEGORIES, clean_row, parse_csv
from pandas.errors import EmptyDataError, ParserError

st.title("Add expenses")

with st.form("add"):
    date = st.date_input("Date", key="date")
    category = st.selectbox("Category", CATEGORIES, key="category")
    note = st.text_input("Note", key="note", max_chars=100)
    amount = st.text_input("Amount", key="amount", placeholder="12.50")
    if st.form_submit_button("Add", type="primary"):
        try:
            row = clean_row({"date": date, "category": category, "note": note, "amount": amount})
        except ValueError as exc:
            st.error(str(exc))   # the form keeps its values, so the user can fix the mistake
        else:
            store().add([row])
            changed("Expense added")
            st.switch_page("app_pages/dashboard.py")

st.subheader("Import CSV")
st.caption("Columns: date (YYYY-MM-DD), category, note, amount")
upload = st.file_uploader("CSV file", type="csv", key="csv")
if upload:
    try:
        rows, errors = parse_csv(upload)
    except (EmptyDataError, ParserError, UnicodeDecodeError) as exc:
        rows, errors = [], [f"unreadable file: {exc}"]
    for error in errors:
        st.error(error)
    # preview first, write on click: a script that writes on upload would write again on every rerun
    if rows and st.button(f"Import {len(rows)} valid rows", key="import"):
        store().add(rows)
        changed(f"Imported {len(rows)}")
        st.switch_page("app_pages/dashboard.py")
