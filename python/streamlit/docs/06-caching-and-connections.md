# Level 6 – Caching, connections and secrets

Topics 56–64. Lab: [`lab06_caching.py`](../labs/apps/lab06_caching.py).

---

## 56. Why cache

Every interaction reruns the script, so an uncached 3-second query costs 3 seconds *per click*. A cached function runs once per distinct set of arguments, and its result is shared by all users.

---

## 57. `st.cache_data`

For **data**: frames, lists, strings, query and API results.

```python
@st.cache_data(ttl="1h")
def load(region: str) -> pd.DataFrame:
    return pd.read_csv(f"https://example.com/{region}.csv")
```

It stores a pickled copy, and each caller gets its **own copy**. Changing the result can't affect other users.

---

## 58. `st.cache_resource`

For **shared objects** you can't or shouldn't copy: ML models, connection pools, API clients.

```python
@st.cache_resource
def model():
    return load_model("model.bin")
```

Everyone gets the **same object**, at the same time, from different threads.

| | `cache_data` | `cache_resource` |
|---|---|---|
| Returns | a copy | the object itself |
| Must be picklable | yes | no |
| Mutating the result | safe | changes it for everyone |
| Must be thread-safe | no | yes |

**Pitfalls.** Caching a DataFrame with `cache_resource` leaks one caller's edits to all others. The lab05 break-it experiment shows it.

---

## 59. Cache keys

The key is the function (its source code) plus its arguments.

- Editing the function's body invalidates its cache.
- Arguments must be hashable. Prefix one with `_` to leave it out of the key: `def query(_conn, sql)`.
- For custom types, pass `hash_funcs={MyType: lambda x: x.id}`.

**Pitfalls.** An underscored argument that *does* affect the result gives wrong answers. If each tenant has its own `_conn`, pass `tenant_id` too. Otherwise tenant B sees tenant A's rows.

---

## 60. Expiry and size

| Option | Effect |
|---|---|
| `ttl="10m"` | recompute after this age |
| `max_entries=100` | drop old entries beyond this count |
| `max_size="500MB"` (`cache_data`) | drop the least recently used entries beyond this size |
| `persist="disk"` (`cache_data`) | survives restarts; ignores `ttl` |
| `scope="session"` | one cache per session |
| `refresh_mode="background"` | return the old value at once, refresh behind the scenes; needs `ttl` |
| `validate=`, `on_release=` (`cache_resource`) | health check, cleanup |

By default nothing expires. A cache keyed on free-text user input grows until the server runs out of memory, so set a limit.

---

## 61. Clearing after writes

```python
load.clear()             # one function
load.clear("north")      # one entry
st.cache_data.clear()    # everything
```

After you write to a database, clear what you cached from it. Lab06's `sell` does so; remove the line and the table shows old stock.

**Senior view.** Clearing covers writes made by *this* process. A second replica or another program can change the data too. A `ttl` is the safety net. We hit this while testing lab10: rows added directly to its database stayed invisible until the cache was cleared.

---

## 62. Connections

```python
conn = st.connection("inventory", type="sql", url="sqlite:///inventory.db")
df = conn.query("SELECT * FROM items WHERE qty < :n", params={"n": 10}, ttl="10m")

with conn.session as s:                          # writes
    s.execute(text("UPDATE items SET qty = :q WHERE name = :n"), {"q": 5, "n": "Mouse"})
    s.commit()
```

`st.connection` caches the connection, and `conn.query` caches results. Don't wrap either in your own cache. SQL needs `sqlalchemy` plus a driver.

**Pitfalls.**
- Always bind parameters. An f-string with user input is SQL injection.
- "Read the stock, check it, then write" is a race between two sessions. Lab06 does it in one statement: `UPDATE ... WHERE qty >= :n`, then checks `rowcount`.

---

## 63. Secrets

```toml
# .streamlit/secrets.toml   (never commit this file)
api_key = "..."

[connections.inventory]
url = "postgresql://user:password@host/db"
```

```python
st.secrets["api_key"]
st.connection("inventory", type="sql")      # reads [connections.inventory]
```

Top-level plain values are also set as environment variables. Hosting platforms have a page for pasting secrets. Commit an example file with fake values, as the labs do.

**Pitfalls.** Reading `st.secrets` with no secrets file raises `StreamlitSecretNotFoundError`. Lab06 catches it and uses a default.

---

## 64. What to cache

- Cache the slow load. Then filter the cached frame outside the function: filtering is cheap and has many combinations.
- Don't cache functions with side effects: on a hit, the effect doesn't happen.
- Don't read `st.session_state` or widgets inside a cached function. Pass values in as arguments, so they're part of the key.
- Per-user data in a global cache is a leak unless the user's ID is an argument.

---

## Check yourself

1. A model and a DataFrame: which decorator for each, and why?
2. What does a leading underscore on an argument do, and how can it cause a data leak?
3. Why can a cached table be out of date even though you clear it after every write?
4. How do you stop two users from both buying the last item?
5. Which cached functions need `max_entries`?
