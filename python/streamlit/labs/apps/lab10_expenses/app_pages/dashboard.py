import streamlit as st
from expense_data import changed, expenses, store
from expense_store import budget_status, month_of

st.title("Dashboard")
df = expenses()
if df.empty:
    st.info("No expenses yet.")
    st.page_link("app_pages/add.py", label="Add your first expense", icon=":material/add:")
    st.stop()

months = sorted(df["date"].dt.strftime("%Y-%m").unique(), reverse=True)
month = st.selectbox("Month", months, key="month")
current = month_of(df, month)

with st.container(horizontal=True):
    st.metric("Spent", int(current["cents"].sum()) / 100, format="dollar", border=True)
    st.metric("Expenses", len(current), border=True)

for row in budget_status(current, store().budgets()).itertuples():
    ratio = row.spent / row.budget if row.budget else 1.0
    st.progress(min(ratio, 1.0), text=f"{row.category}: {row.spent:,.2f} of {row.budget:,.2f}")
    if row.over:
        st.warning(f"{row.category} is over budget.")

left, right = st.columns(2)
left.subheader("By category")
left.bar_chart(current.groupby("category", as_index=False)["amount"].sum(), x="category", y="amount",
               alt="Spending per category")
right.subheader("By day")
right.bar_chart(current.groupby("date", as_index=False)["amount"].sum(), x="date", y="amount",
                alt="Spending per day")


@st.dialog("Delete expenses?")
def confirm_delete(ids: list[int]) -> None:
    st.write(f"This permanently deletes {len(ids)} expense(s).")
    if st.button("Delete", type="primary", key="confirm_delete"):
        store().delete(ids)
        changed(f"Deleted {len(ids)}")
        st.rerun()


st.subheader("Expenses")
event = st.dataframe(
    current, hide_index=True, on_select="rerun", selection_mode="multi-row", key=f"table_{month}",
    alt=f"Expenses in {month}",
    column_order=["date", "category", "note", "amount"],
    column_config={"date": st.column_config.DateColumn("Date"),
                   "amount": st.column_config.NumberColumn("Amount", format="dollar")})
with st.container(horizontal=True):
    if st.button("Delete selected", disabled=not event.selection.rows, key="delete"):
        confirm_delete(current.iloc[event.selection.rows]["id"].tolist())
    st.download_button("Export CSV", current[["date", "category", "note", "amount"]].to_csv(index=False),
                       f"expenses-{month}.csv", mime="text/csv", on_click="ignore")
