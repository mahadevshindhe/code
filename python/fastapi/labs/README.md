# FastAPI lessons

45 small apps, one topic per file, following the order of the
[FastAPI docs](https://fastapi.tiangolo.com/). Each file holds the app, its tests, and links
to the docs pages it covers.

## Setup

```powershell
python -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

## Use

```powershell
fastapi dev tutorial/01_first_steps.py   # run a lesson, then open http://127.0.0.1:8000/docs
pytest tutorial/01_first_steps.py        # test one lesson
pytest                                   # test all (the first run can take a few minutes)
```

## Tutorial

| Lesson | What it shows |
|---|---|
| [01_first_steps](tutorial/01_first_steps.py) | First steps |
| [02_path_params](tutorial/02_path_params.py) | Path parameters: types, enums, numeric limits, paths inside paths |
| [03_query_params](tutorial/03_query_params.py) | Query parameters: defaults, optional, required, lists, custom checks |
| [04_query_param_models](tutorial/04_query_param_models.py) | Group related query parameters in one Pydantic model |
| [05_request_body](tutorial/05_request_body.py) | Request body: models, field rules, several bodies in one request |
| [06_nested_models](tutorial/06_nested_models.py) | Nested models, richer data types, and examples shown in /docs |
| [07_body_updates](tutorial/07_body_updates.py) | PUT replaces, PATCH changes only what was sent |
| [08_headers_and_cookies](tutorial/08_headers_and_cookies.py) | Read headers and cookies, one by one or as a model |
| [09_response_model](tutorial/09_response_model.py) | Control what leaves the API: response models and status codes |
| [10_forms_and_files](tutorial/10_forms_and_files.py) | HTML forms and file uploads |
| [11_handling_errors](tutorial/11_handling_errors.py) | HTTPException, your own exceptions, and changing the 422 body |
| [12_docs_metadata](tutorial/12_docs_metadata.py) | Make /docs useful: titles, tags, summaries, deprecation |
| [13_dependencies](tutorial/13_dependencies.py) | Dependencies: share logic with functions, classes and sub-dependencies |
| [14_dependencies_on_routes](tutorial/14_dependencies_on_routes.py) | Dependencies that only guard: on one route, or on the whole app |
| [15_dependencies_with_yield](tutorial/15_dependencies_with_yield.py) | Setup and cleanup around a request, including rollback on error |
| [16_oauth2_jwt](tutorial/16_oauth2_jwt.py) | Log in with a password, get a JWT, use it to identify the user |
| [17_middleware_and_cors](tutorial/17_middleware_and_cors.py) | Run code around every request, and allow a browser app from another origin |
| [18_sql_database](tutorial/18_sql_database.py) | Create, read, update, delete and paginate with SQLModel and SQLite |
| [19_bigger_applications](tutorial/19_bigger_applications.py) | Split an app into routers |
| [20_background_tasks](tutorial/20_background_tasks.py) | Do work after the response has been sent |
| [21_stream_json_lines](tutorial/21_stream_json_lines.py) | Stream many JSON objects, one per line, by using yield |
| [22_server_sent_events](tutorial/22_server_sent_events.py) | Push events to a browser (EventSource), resuming after a disconnect |
| [23_static_files_and_frontend](tutorial/23_static_files_and_frontend.py) | Serve plain files, or a built frontend with client-side routing |
| [24_mcp_server](tutorial/24_mcp_server.py) | Offer a function to AI assistants as an MCP tool, and to everyone else as an API |
| [25_testing](tutorial/25_testing.py) | Test without the real thing: replace a dependency, check many inputs at once |

## Advanced

| Lesson | What it shows |
|---|---|
| [26_response_control](advanced/26_response_control.py) | Set status, headers and cookies, or return a Response yourself |
| [27_custom_response](advanced/27_custom_response.py) | Return HTML, plain text, redirects and downloads |
| [28_additional_responses](advanced/28_additional_responses.py) | Document the error responses a route can give |
| [29_stream_data](advanced/29_stream_data.py) | Stream text or bytes without building the whole body in memory |
| [30_json_base64_bytes](advanced/30_json_base64_bytes.py) | Carry small binary values inside JSON. For real files, prefer uploads (lesson 10) |
| [31_request_limits](advanced/31_request_limits.py) | Refuse oversized bodies and bodies without a JSON content type |
| [32_advanced_dependencies](advanced/32_advanced_dependencies.py) | Dependencies that take settings: an object with `__call__` |
| [33_http_basic_auth](advanced/33_http_basic_auth.py) | The browser's built-in login prompt |
| [34_oauth2_scopes](advanced/34_oauth2_scopes.py) | Permissions: each route states the scopes it needs |
| [35_using_request_directly](advanced/35_using_request_directly.py) | Read the raw request, for example to check a webhook signature |
| [36_dataclasses](advanced/36_dataclasses.py) | Standard dataclasses work where Pydantic models do |
| [37_sub_applications_and_proxy](advanced/37_sub_applications_and_proxy.py) | Mount one app inside another, and run behind a path prefix |
| [38_templates](advanced/38_templates.py) | Render HTML pages with Jinja2 |
| [39_websockets](advanced/39_websockets.py) | A chat room over WebSockets |
| [40_lifespan](advanced/40_lifespan.py) | Load something once at startup, release it at shutdown |
| [41_settings](advanced/41_settings.py) | Typed configuration from environment variables or a .env file |
| [42_openapi_webhooks_and_callbacks](advanced/42_openapi_webhooks_and_callbacks.py) | Document requests that YOUR app sends to others. You still write the sending code |
| [43_async_tests](advanced/43_async_tests.py) | Tests that are async themselves, for example to await other async code |
| [44_opentelemetry](advanced/44_opentelemetry.py) | Trace requests. FastAPI creates the spans, you choose where they go |
| [45_custom_route](advanced/45_custom_route.py) | Change how a group of routes handles requests, with a custom APIRoute |

## Run a lesson in Docker

```powershell
docker build --build-arg LESSON=tutorial/01_first_steps.py -t lesson .
docker run --rm -p 8000:8000 lesson
```

## Not covered

GraphQL, WSGI, client generation, customising the docs pages, HTTPS and cloud hosting,
and database migrations (Alembic).
