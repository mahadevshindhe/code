# Level 5 – Data and charts

Topics 45–55. Lab: [`lab05_data.py`](../labs/apps/lab05_data.py).

---

## 45. Showing tables

| Call | Use |
|---|---|
| `st.dataframe` | interactive: sort, search, resize, download, select |
| `st.table` | static; good for a few rows |
| `st.data_editor` | editable |
| `st.json` | nested data |
| `st.metric` | one number |

`st.dataframe` accepts pandas, Polars, PyArrow, lists of dicts and more. Data travels to the browser as Arrow.

---

## 46. Column configuration

```python
st.dataframe(df, hide_index=True, column_order=["region", "revenue", "trend"], column_config={
    "region": "Region",                                                   # rename
    "revenue": st.column_config.NumberColumn("Revenue", format="dollar"),
    "share": st.column_config.ProgressColumn("Share", min_value=0, max_value=1),
    "trend": st.column_config.LineChartColumn("Trend"),                   # a list in each cell
    "url": st.column_config.LinkColumn("Link"),
    "internal_id": None,                                                  # hide
})
```

Format for display here. Keep the numbers as numbers, so sorting works.

**Pitfalls.** Hidden columns are still sent to the browser. Drop confidential columns from the frame.

---

## 47. Selections

```python
event = st.dataframe(df, on_select="rerun", selection_mode="single-row", key="summary")
if event.selection.rows:
    row = df.iloc[event.selection.rows[0]]
```

`rows` holds **positions** in the frame you passed, even if the user sorted the view. Use `iloc`, not `loc`.

**Pitfalls.** If the frame changes (a filter, a deletion), old positions point at other rows. Lab10 gives each month's table its own `key`, and asks for confirmation before deleting.

---

## 48. Editing data

```python
edited = st.data_editor(df, num_rows="dynamic", disabled=["id"], key="editor", column_config={
    "target": st.column_config.NumberColumn(min_value=0, required=True)})
```

The return value is the full edited frame. `st.session_state.editor` holds only the changes: `edited_rows`, `added_rows`, `deleted_rows`.

**Pitfalls.**
- Don't assign the result back to the input (`df = st.data_editor(df)` stored in session state). The input changes, the editor resets, and edits seem to vanish every second time. Keep the original, use the returned copy.
- New rows can be partly empty. Lab05's `target_errors` checks the result in Python.

---

## 49. Large tables

- Above 150,000 rows, `st.dataframe` loads rows lazily: only what's on screen is sent. `lazy=True` forces it.
- One message to the browser is limited to `server.maxMessageSize` (200 MB).
- Better: aggregate or page on the server. `st.pagination(num_pages)` returns the current page, starting at 1, and goes back to page 1 when the page count changes.

```python
page = st.pagination(pages)
st.table(df.iloc[(page - 1) * size: page * size])
```

---

## 50. Built-in charts

`st.line_chart`, `st.area_chart`, `st.bar_chart` and `st.scatter_chart` take a frame plus column names:

```python
st.bar_chart(df, x="region", y="revenue", color="product", horizontal=True, stack=False)
```

- Wide data (one column per series) needs no arguments. Long data uses `color=`.
- They're interactive (zoom, tooltips) and follow the theme.

---

## 51. Chart libraries

| Library | Call | Choose it for |
|---|---|---|
| ECharts (bundled) | `st.echarts_chart(option_dict)` | dashboards, gauges, Sankey, big data |
| Altair (bundled) | `st.altair_chart` | layered and faceted statistical charts |
| Vega-Lite | `st.vega_lite_chart` | an existing spec |
| Plotly (install) | `st.plotly_chart` | 3D, scientific |
| Matplotlib (install) | `st.pyplot(fig)` | an existing figure; static |

Use one library per page, so charts look alike.

**Pitfalls.** With Matplotlib, create `fig, ax = plt.subplots()` and pass `fig`. The global `plt` state isn't thread-safe, and two users can draw on each other's figure.

---

## 52. Chart selections

Charts can send clicks back to Python:

```python
pick = alt.selection_point(name="pick", fields=["region"])
event = st.altair_chart(chart.add_params(pick), on_select="rerun", key="c")
event.selection          # {"pick": [{"region": "North"}]}
```

`st.plotly_chart`, `st.echarts_chart`, `st.vega_lite_chart` and `st.pydeck_chart` also take `on_select`.

---

## 53. Maps

`st.map(df)` plots points from `lat`/`lon` columns; `size` is in metres. For layers, polygons or 3D use `st.pydeck_chart`.

---

## 54. Diagrams

`st.mermaid_chart("flowchart LR\n A --> B")` and `st.graphviz_chart(dot)` draw diagrams from text. Neither needs a Graphviz installation: rendering happens in the browser.

---

## 55. Choosing a chart

- Comparison: bars. Change over time: lines. Relationship: scatter. Share of a whole: a stacked bar, or a pie with very few slices.
- Start bar axes at zero.
- Three daily series in an area chart hide each other's shape. Lab05 shows both, so you can compare the line and area versions.
- State the takeaway in the title or `alt`.

---

## Check yourself

1. `event.selection.rows` returns `[2]`. Which row is that after the user sorted the table?
2. Why do edits vanish when you feed `st.data_editor`'s output back as its input?
3. Is a column set to `None` in `column_config` secret?
4. Your table has 5 million rows. What are your options?
5. Why avoid the global `plt` in a Streamlit app?
