import pandas as pd
import streamlit as st
from expense_data import changed, store
from expense_store import CATEGORIES

st.title("Monthly budgets")
saved = store().budgets()
table = pd.DataFrame({"category": CATEGORIES,
                      "budget": [saved[c] / 100 if c in saved else None for c in CATEGORIES]})
edited = st.data_editor(
    table, hide_index=True, disabled=["category"], key="budget_editor", alt="Budget per category",
    column_config={"budget": st.column_config.NumberColumn("Budget", min_value=0, step=0.01, format="dollar")})

if st.button("Save", type="primary", key="save"):
    store().set_budgets({r.category: round(r.budget * 100)
                         for r in edited.itertuples() if pd.notna(r.budget) and r.budget >= 0})
    changed("Budgets saved")
    st.rerun()
