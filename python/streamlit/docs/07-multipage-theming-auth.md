# Level 7 – Multipage apps, theming and login

Topics 65–74. Lab: [`lab07_multipage/`](../labs/apps/lab07_multipage/app.py).

---

## 65. Pages and navigation

```python
# app.py: the file you pass to `streamlit run`
page = st.navigation({
    "General": [st.Page("app_pages/home.py", title="Home", icon=":material/home:", default=True)],
    "Analysis": [st.Page("app_pages/reports.py", title="Reports")],
})
page.run()
```

The entrypoint is a **frame**: it runs on every rerun, whichever page is open. Put shared things there (page config, login check, logo), then call `page.run()`.

- A page is a file or a function.
- `position="top"` or `"hidden"` moves or hides the menu.
- `visibility="hidden"` keeps a page out of the menu but reachable.

An older style finds files in a `pages/` folder automatically. It still works, but `st.navigation` replaces it. Avoid naming your folder `pages/` when you use `st.navigation`.

---

## 66. Moving between pages

- `st.page_link("app_pages/reports.py", label="Reports")`: a link.
- `st.switch_page("app_pages/home.py")`: jump from code. Nothing after it runs.
- Both accept `query_params`.

Session state is shared between pages. Widget values aren't kept when you leave, unless you set `persist_state="session"` (topic 35).

**Pitfalls.** Opening a page by typing its URL starts a new session.

---

## 67. Login

Streamlit supports OpenID Connect (Google, Microsoft, Okta, Auth0...).

```bash
pip install "streamlit[auth]"
```

```toml
# .streamlit/secrets.toml
[auth]
redirect_uri = "http://localhost:8501/oauth2callback"
cookie_secret = "a long random string"
client_id = "..."
client_secret = "..."
server_metadata_url = "https://accounts.google.com/.well-known/openid-configuration"
```

```python
if not st.user.is_logged_in:
    st.button("Log in", on_click=st.login)
    st.stop()
st.write(f"Hello, {st.user.name}")
st.button("Log out", on_click=st.logout)
```

Register the same `redirect_uri` with your provider, and change both when you deploy.

**Pitfalls.**
- A password box compared with a secret isn't a login: no identity, no expiry, no audit.
- Without `[auth]`, `st.user.is_logged_in` doesn't exist. Lab07 uses `st.user.get("is_logged_in")`.
- `st.logout()` ends the app's login, not always the provider's.

---

## 68. Roles and permissions

Logging in says *who* the user is. You still decide *what* they may do.

```python
def allowed(role, needed):
    return role in ROLES and ROLES.index(role) >= ROLES.index(needed)
```

Lab07 checks twice:
1. `app.py` registers only the pages the role may see.
2. Each protected page calls `require("admin")` first.

**Senior view.** The second check looks redundant until someone registers the page elsewhere. Also filter data on the server by user. Hiding a column or a button isn't access control.

---

## 69. Configuration

Priority, highest first: command-line flags → environment variables (`STREAMLIT_SERVER_PORT`) → the project's `.streamlit/config.toml` → the one in your home folder.

```toml
[server]
port = 8501
maxUploadSize = 20

[client]
showErrorDetails = "none"      # production: no tracebacks in the browser
```

`streamlit config show` prints every option with its explanation. Lab07 has its own config next to its `app.py`.

---

## 70. Theming

```toml
[theme]
base = "light"
primaryColor = "#0f766e"
baseRadius = "medium"
chartCategoricalColors = ["#0f766e", "#b45309"]

[theme.sidebar]
backgroundColor = "#f0fdfa"
```

Define `[theme.light]` and `[theme.dark]` to support both modes. Fonts, borders and heading sizes are configurable too. `st.context.theme.type` tells you which mode is active.

**Senior view.** Do styling in the config. Custom CSS that targets Streamlit's internal class names breaks on upgrades. If you must, give the element a `key` and target `.st-key-<key>`.

---

## 71. Logo and static files

`st.logo("logo.png")` puts a logo in the top-left corner. With `server.enableStaticServing = true`, files in `static/` next to the app are served at `app/static/<file>`. They're public: anyone with the URL can fetch them.

---

## 72. Request context

`st.context` exposes `headers`, `cookies`, `locale`, `timezone`, `url`, `ip_address` and `theme`, all read-only.

**Pitfalls.** Clients can forge headers. Trust an identity header only if your proxy sets it *and* removes any copy the client sent.

---

## 73. Structuring a project

```text
my_app/
  app.py               navigation and shared frame
  app_pages/           one file per page: UI only
  my_store.py          data access and rules: no st. calls
  .streamlit/          config.toml, secrets.toml (ignored by git)
  tests/
  pyproject.toml
```

Keep rules out of page files. Lab10's `expense_store.py` never imports Streamlit, so its tests need no UI.

**Pitfalls.** Imported modules run once per process, not per rerun. Put `st.` calls in functions, not at a module's top level, or they appear for the first visitor only.

---

## 74. Logout and leftovers

On logout, clear the session (`st.session_state.clear()`), so the next user of the same tab doesn't see the previous user's data. Lab07's `logout` does this.

---

## Check yourself

1. Which code belongs in the entrypoint, and how often does it run?
2. Why does the admin page check the role again?
3. How do you keep a widget's value while the user visits another page?
4. Where do you set a port for one run only, and which setting wins?
5. Why is a header like `X-User` not proof of identity?
