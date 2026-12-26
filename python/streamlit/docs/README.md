# Streamlit — Documentation

A complete Streamlit track for people who know basic Python: from the first script to tested, deployed multipage apps.
Target version: **Streamlit 1.69** on Python 3.12+. Hands-on apps with pytest suites are in [`../labs/`](../labs/README.md).

Older versions lack some elements used here. For example, `st.card` needs 1.69 and `st.grid` 1.67. Check yours with `streamlit version`.

## How each topic is written

- **Concept** and a short **example**.
- **Senior view**: trade-offs in real systems.
- **Pitfalls**: what breaks.

Each level ends with "Check yourself" questions.

## Levels

| Level | File | Topics | Lab |
|-------|------|--------|-----|
| 1 – Foundations and the rerun model | [01-foundations.md](01-foundations.md) | 1–10 | lab01 |
| 2 – Widgets | [02-widgets.md](02-widgets.md) | 11–21 | lab02 |
| 3 – Layout, containers and status | [03-layout-and-status.md](03-layout-and-status.md) | 22–32 | lab03 |
| 4 – State and execution flow | [04-state-and-flow.md](04-state-and-flow.md) | 33–44 | lab04 |
| 5 – Data and charts | [05-data-and-charts.md](05-data-and-charts.md) | 45–55 | lab05 |
| 6 – Caching, connections and secrets | [06-caching-and-connections.md](06-caching-and-connections.md) | 56–64 | lab06 |
| 7 – Multipage apps, theming and login | [07-multipage-theming-auth.md](07-multipage-theming-auth.md) | 65–74 | lab07 |
| 8 – Chat, streaming and media | [08-chat-and-media.md](08-chat-and-media.md) | 75–83 | lab08 |
| 9 – Testing, components and production | [09-testing-components-production.md](09-testing-components-production.md) | 84–95 | lab09 |
| 10 – Capstone | [10-capstone.md](10-capstone.md) | 96–102 | lab10 |

## Suggested path

- **New to Streamlit:** Levels 1–5 in order, with their labs. Then 6 and 10.
- **Already building apps:** Levels 4 and 6 first (most bugs live there), then 7 and 9.
- **Building an AI chat app:** Levels 1, 4, 6, 8.
- **Interview prep:** the "Check yourself" sections, then topic 102.

## Which tool when

| I want to... | Use | Topic |
|---|---|---|
| remember something between clicks | `st.session_state` | 33 |
| avoid repeating slow work | `st.cache_data` | 57 |
| share a model or connection | `st.cache_resource` | 58 |
| submit several inputs together | `st.form` | 39 |
| rerun only part of the page | `st.fragment` | 41 |
| refresh on a timer | `st.fragment(run_every=...)` | 42 |
| share a view by link | `bind="query-params"` | 43 |
| keep a value across pages | `persist_state="session"` | 35 |
| ask "are you sure?" | `st.dialog` | 27 |

## Official references

- [Documentation](https://docs.streamlit.io) and [API reference](https://docs.streamlit.io/develop/api-reference)
- [2026 release notes](https://docs.streamlit.io/develop/quick-reference/release-notes/2026)
- `streamlit docs st.<name>` prints the docs for your installed version, offline
