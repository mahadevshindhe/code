# Level 9 – Testing, components and production

Topics 84–95. Labs: [`lab09_production.py`](../labs/apps/lab09_production.py), [`lab09_server.py`](../labs/apps/lab09_server.py), and every file in [`tests/`](../labs/tests/).

---

## 84. Testing with `AppTest`

`AppTest` runs your script in the test process, without a server or browser.

```python
from streamlit.testing.v1 import AppTest

def test_greeting():
    at = AppTest.from_file("app.py").run()
    at.text_input(key="name").set_value("Ana").run()
    assert not at.exception
    assert at.header[0].value == "Hello, Ana!"
```

Find elements by position (`at.button[0]`) or by key (`at.button(key="save")`). Nothing happens until you call `.run()`.

---

## 85. Setting the scene

```python
at = AppTest.from_file("app.py")
at.session_state["role"] = "admin"
at.secrets["api_key"] = "test"
at.query_params["status"] = "Done"
at.user = {"is_logged_in": True, "email": "a@example.com"}
at.run()
at.switch_page("app_pages/reports.py").run()
```

For multipage apps, always start from the entrypoint.

---

## 86. What `AppTest` can't see

- Anything done by the browser: component JavaScript, CSS, URL updates from `bind`, number formats.
- Edits in `st.data_editor`: `set_value` isn't supported.

Use a browser tool such as Playwright for those, and keep such tests few.

**Senior view.** Put rules in plain functions and test them directly. Use `AppTest` for wiring: does the click reach the function, does the error show?

**Pitfalls.**
- Caches are global to the test process. Clear them between tests (see `tests/conftest.py`).
- The default timeout is 3 seconds. The first import of pandas and friends can take longer on a cold machine: we saw over 20 seconds on Windows. Import them in `conftest.py` and raise `default_timeout`.

---

## 87. Making scripts importable

```python
def convert(value): ...

def main():
    st.title("Converter")

if __name__ == "__main__":
    main()
```

`streamlit run` and `AppTest` run the file as `__main__`, so the app starts. A test can `import` the file without starting it.

---

## 88. Custom components

When no built-in element fits, write one with HTML, CSS and JavaScript:

```python
counter = st.components.v2.component(
    "counter",
    html="<button>+</button>",
    js="""export default function ({ data, parentElement, setStateValue }) {
            parentElement.querySelector("button").onclick =
              () => setStateValue("value", data.value + 1);
          }""")

result = counter(key="c", data={"value": 0}, default={"value": 0}, on_value_change=lambda: None)
result.value
```

- `data` goes from Python to the browser.
- `setStateValue(name, v)` sends a lasting value back; `setTriggerValue` one that lasts a single run.
- Each value needs an `on_<name>_change` callback; an empty one is fine.
- Theme colours are available as CSS variables such as `var(--st-primary-color)`.

Register the component once, at module level. To keep both sides in step, feed the current state back through `data`, as lab09's `counter` does.

**Pitfalls.** Component HTML isn't sanitised. Send user text through `data` and set it with `textContent`. Values coming back can be forged, so validate them (`clamp_count`). For new components use `v2`, not `v1`.

---

## 89. Performance checklist

1. Measure first: time the sections with `time.perf_counter()`.
2. Cache slow loads (Level 6).
3. Skip hidden work: `.open` on tabs and expanders (topic 26).
4. Isolate busy widgets in a fragment (topic 41).
5. Batch inputs with a form or `on_change="ignore"`.
6. Send less data: aggregate, paginate.

---

## 90. Parallel fragments

```python
@st.fragment(parallel=True)
def panel(name):
    st.metric(name, slow_query(name))
```

On a full run, parallel fragments overlap. Lab09 has three panels of 1 second each: 3.0 s one after another, under 2 s in parallel.

They suit waiting (queries, APIs). For CPU work in pure Python, the GIL limits the gain. Inside them you can't write to outside containers such as the sidebar, and changes to shared session state need care.

---

## 91. Long jobs

A script run is tied to its session. If the user leaves, the run stops. For work longer than some seconds, hand it to a queue or worker (Celery, a cloud job), store the job ID, and poll with `@st.fragment(run_every="5s")`.

Your own threads can't call `st.` functions: they have no session. Have them return data, and draw it in the script.

---

## 92. `st.App`: routes, middleware and hooks

```python
app = st.App("main.py", routes=[Route("/healthz", healthz)], on_script_error=report)
```

`st.App` is an ASGI app. Start it with `streamlit run server.py` or `uvicorn server:app`. It adds HTTP routes, middleware, startup and shutdown hooks (`lifespan`), and one place to report errors. The paths `/_stcore/`, `/media/`, `/component/` and `/static/` are reserved.

`/_stcore/health` exists in every Streamlit app and is enough for most load balancers.

---

## 93. Deployment

| Option | Notes |
|---|---|
| Streamlit Community Cloud | free, from a GitHub repository |
| Container platform (Cloud Run, ECS, Kubernetes) | full control |
| A VM behind nginx or Caddy | simple, you patch it |
| Snowflake | next to your data |

```dockerfile
FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
RUN useradd --create-home app
USER app
EXPOSE 8501
HEALTHCHECK CMD ["python", "-c", "import urllib.request; urllib.request.urlopen('http://localhost:8501/_stcore/health')"]
CMD ["streamlit", "run", "app.py", "--server.address=0.0.0.0", "--server.headless=true"]
```

Pin versions in `requirements.txt`. Pass secrets at run time; never copy `secrets.toml` into the image.

---

## 94. Scaling

- The proxy must support **WebSockets**.
- With several replicas you need **sticky sessions**: session state lives in one process.
- Set the same `server.cookieSecret` on all replicas.
- Local files and SQLite don't work across replicas. Use a database server.
- A disconnected session is kept for `server.disconnectedSessionTTL` (120 s), then its state may be removed.

---

## 95. Security checklist

- [ ] HTTPS in front of the app; login for anything not public
- [ ] permissions checked on the server, in each page
- [ ] `client.showErrorDetails = "none"` or an `on_script_error` handler
- [ ] SQL parameters bound; uploads parsed inside `try` and size-limited
- [ ] no `unsafe_allow_html` with user or model text
- [ ] secrets outside git and outside images
- [ ] XSRF protection left on (`server.enableXsrfProtection`)
- [ ] user ID in the key of every cache that holds personal data
- [ ] no `pickle.load` or `eval` on user input

---

## Check yourself

1. Name two things `AppTest` can't test.
2. Why do tests need cleared caches?
3. How does user text get safely into a custom component?
4. Why do several replicas need sticky sessions?
5. A 10-minute export: where does it run, and how does the user see progress?
