# Task Management API

A REST API for projects, tasks, assignments, file attachments and email notifications, built with FastAPI and PostgreSQL. It implements [the requirement document](Task-Management-Api-Requirement-Document.md).

- [Quick start](#quick-start)
- [Architecture](#architecture)
- [Data model](#data-model)
- [How it works](#how-it-works)
- [API reference](#api-reference)
- [Testing](#testing)
- [Configuration](#configuration)
- [Design decisions](#design-decisions)
- [Known limits](#known-limits)

## Quick start

### With Docker

```bash
cp .env.example .env
python -c "import secrets; print(secrets.token_urlsafe(48))"   # paste into SECRET_KEY in .env
docker compose up -d --build
```

Migrations run when the API container starts.

| URL | What it is |
| :--- | :--- |
| http://localhost:8000/docs | Swagger UI |
| http://localhost:8000/health | Health check |
| http://localhost:8025 | Mailpit, which catches every email the API sends |

### Local development

Needs Python 3.11+ and Docker for PostgreSQL and Mailpit.

```bash
python -m venv .venv
.venv\Scripts\activate            # Linux/macOS: source .venv/bin/activate
pip install -r requirements-dev.txt
docker compose up -d db mailpit   # stop the api container first if it is running: both use port 8000
alembic upgrade head
fastapi dev app/main.py
```

### Create an admin

Registration always creates normal users. This command creates an admin and prompts for a password, or promotes the user if the email is already registered:

```bash
docker compose exec api python -m app.create_admin admin@example.com
# or locally: python -m app.create_admin admin@example.com
```

### Use the API from Swagger

1. Call `POST /api/v1/auth/register`, then `POST /api/v1/auth/login`.
2. Copy `access_token` from the response, click **Authorize** and paste it.

## Architecture

### System context

```mermaid
flowchart LR
    client["Client<br/>web, mobile, Bruno"]
    subgraph system["Task Management system"]
        api["FastAPI application"]
        db[("PostgreSQL")]
        files[["Upload directory"]]
    end
    smtp["SMTP server<br/>Mailpit in development"]

    client -- "HTTP + JWT" --> api
    api -- "asyncpg" --> db
    api -- "read / write" --> files
    api -- "background email" --> smtp
```

### Layers

Each layer calls only the ones below it. Endpoints know HTTP, services know the business rules and own the transaction, and repositories know SQL.

```mermaid
flowchart TD
    mw["Middleware<br/>request ID, access log, CORS"]
    ep["Endpoints: app/api<br/>routing, status codes, OpenAPI"]
    deps["Dependencies: app/core<br/>session, current user, admin check, rate limit"]
    sch["Schemas: app/schemas<br/>Pydantic validation and output"]
    svc["Services: app/services<br/>ownership, business rules, commit"]
    repo["Repositories: app/repositories<br/>queries, filters, pagination"]
    mod["Models: app/models<br/>SQLAlchemy tables"]
    db[("PostgreSQL")]
    err["Exception handlers<br/>one error format"]

    mw --> ep
    ep --> deps
    ep --> sch
    ep --> svc
    svc --> repo
    repo --> mod
    mod --> db
    svc -. "raises AppError" .-> err
    deps -. "raises AppError" .-> err
```

### Deployment

```mermaid
flowchart LR
    host["Your machine"]
    subgraph compose["docker compose"]
        api["api<br/>alembic upgrade head, then uvicorn<br/>runs as a non-root user"]
        db["db<br/>postgres:17-alpine"]
        mail["mailpit"]
        v1[("db_data volume")]
        v2[("uploads volume")]
    end
    host -- ":8000" --> api
    host -- ":8025" --> mail
    host -- "127.0.0.1:5432" --> db
    api -- "waits until healthy" --> db
    api -- ":1025" --> mail
    db --- v1
    api --- v2
```

### Project structure

```text
app/
  main.py            application, middleware, routers
  create_admin.py    command that creates or promotes an admin
  api/               health check and OpenAPI error helper
  api/v1/            auth, projects, tasks and attachments, admin
  core/              config, security, dependencies, errors, logging, rate limit
  db/                engine, session, declarative base
  models/            SQLAlchemy models
  schemas/           Pydantic schemas
  services/          business logic
  repositories/      database queries
migrations/          Alembic migrations
tests/               pytest suite
bruno/               Bruno collection
```

## Data model

```mermaid
erDiagram
    USERS ||--o{ PROJECTS : owns
    USERS ||--o{ TASKS : "is assigned"
    USERS ||--o{ TASKS : creates
    USERS ||--o{ ATTACHMENTS : uploads
    USERS ||--o{ REFRESH_TOKENS : holds
    PROJECTS ||--o{ TASKS : contains
    TASKS ||--o{ ATTACHMENTS : has

    USERS {
        uuid id PK
        string name
        string email UK
        string hashed_password
        enum role "user, admin"
        bool is_active
        timestamptz created_at
        timestamptz updated_at
    }
    REFRESH_TOKENS {
        uuid id PK "the token's jti claim"
        uuid user_id FK
        timestamptz expires_at
        timestamptz revoked_at
        timestamptz created_at
    }
    PROJECTS {
        uuid id PK
        string title
        text description
        uuid owner_id FK
        timestamptz deleted_at "soft delete"
        timestamptz created_at
        timestamptz updated_at
    }
    TASKS {
        uuid id PK
        string title
        text description
        enum status
        enum priority
        timestamptz due_date
        uuid project_id FK
        uuid assignee_id FK
        uuid created_by FK
        timestamptz deleted_at "soft delete"
        timestamptz created_at
        timestamptz updated_at
    }
    ATTACHMENTS {
        uuid id PK
        string file_name
        string file_path "never returned by the API"
        int file_size
        string content_type
        uuid task_id FK
        uuid uploaded_by FK
        timestamptz created_at
    }
```

Indexes: `users.email` (unique), `projects.owner_id`, `tasks.project_id`, `tasks.assignee_id`, `tasks.status`, `attachments.task_id`, `refresh_tokens.user_id`.

After changing a model, create and apply a migration:

```bash
alembic revision --autogenerate -m "describe the change"
alembic upgrade head
```

## How it works

### Login, refresh and logout

Access tokens last 15 minutes and are not stored. Refresh tokens last 7 days, are recorded in the database and work once.

```mermaid
sequenceDiagram
    actor C as Client
    participant A as API
    participant D as PostgreSQL

    C->>A: POST /auth/login
    A->>D: find user by email
    A->>A: verify bcrypt hash
    A->>D: store refresh token ID
    A-->>C: access token + refresh token

    C->>A: request with access token
    A->>A: verify signature and expiry
    A->>D: load user, check is_active
    A-->>C: 200

    C->>A: POST /auth/refresh
    A->>D: revoke this refresh token if still active
    alt token was active
        A->>D: store new refresh token ID
        A-->>C: new token pair
    else token was already used or revoked
        A->>D: revoke all refresh tokens of the user
        A-->>C: 401 TOKEN_REVOKED
    end

    C->>A: POST /auth/logout
    A->>D: revoke refresh token
    A-->>C: 204
```

### Assigning a task

```mermaid
sequenceDiagram
    actor C as Project owner
    participant E as Endpoint
    participant S as Task service
    participant R as Repositories
    participant B as Background task
    participant M as SMTP

    C->>E: PATCH /tasks/{id} with assignee_id
    E->>E: validate body, authenticate
    E->>S: update_task
    S->>R: load task and its project
    S->>S: check access
    S->>R: load assignee, must be active
    S->>R: commit
    S->>B: queue email
    E-->>C: 200 with the updated task
    B->>M: send email
    Note over B,M: Runs after the response.<br/>A failure is logged and never reaches the client.
```

### Who can access a task

```mermaid
flowchart TD
    start(["Request for a task"]) --> live{"Task and project<br/>exist, not deleted?"}
    live -- no --> nf["404"]
    live -- yes --> manage{"Project owner<br/>or admin?"}
    manage -- yes --> ok["Allowed"]
    manage -- no --> assignee{"Assignee?"}
    assignee -- no --> nf
    assignee -- yes --> read{"Changing or deleting<br/>the task?"}
    read -- no --> ok
    read -- yes --> fb["403 TASK_READ_ONLY"]
```

| Action | Owner | Assignee | Admin | Anyone else |
| :--- | :---: | :---: | :---: | :---: |
| View, change or delete a project | yes | 404 | yes | 404 |
| Create or list tasks in a project | yes | 404 | yes | 404 |
| View a task | yes | yes | yes | 404 |
| Change or delete a task | yes | 403 | yes | 404 |
| Upload, list or download attachments | yes | yes | yes | 404 |
| Delete an attachment | uploader only | uploader only | yes | 404 |

### Task statuses

The values are `todo`, `in_progress`, `in_review`, `done` and `cancelled`. A task can move between any two of them, because the requirements define no transition rules. This is the usual path:

```mermaid
stateDiagram-v2
    [*] --> todo
    todo --> in_progress
    in_progress --> in_review
    in_review --> done
    in_review --> in_progress
    todo --> cancelled
    in_progress --> cancelled
    done --> [*]
    cancelled --> [*]
```

Moving to `done` emails the task's creator and assignee.

## API reference

The full schemas and examples are at `/docs`. Every path below except `/health` starts with `/api/v1`.

| Method | Path | Purpose | Access |
| :--- | :--- | :--- | :--- |
| GET | `/health` | Health check, including the database | Public |
| POST | `/auth/register` | Create an account | Public |
| POST | `/auth/login` | Get a token pair | Public |
| POST | `/auth/refresh` | Swap a refresh token for a new pair | Public |
| POST | `/auth/logout` | Revoke a refresh token | User |
| GET, PATCH | `/auth/me` | View or update your profile | User |
| POST | `/auth/change-password` | Change password, revoke refresh tokens | User |
| POST, GET | `/projects` | Create or list projects | User |
| GET, PATCH, DELETE | `/projects/{project_id}` | One project | Owner, admin |
| POST, GET | `/projects/{project_id}/tasks` | Create or list tasks | Owner, admin |
| GET | `/tasks/my` | Tasks assigned to you | User |
| GET, PATCH, DELETE | `/tasks/{task_id}` | One task | See above |
| POST, GET | `/tasks/{task_id}/attachments` | Upload or list files | See above |
| GET, DELETE | `/tasks/{task_id}/attachments/{attachment_id}` | Download or delete a file | See above |
| GET | `/admin/users` | List users | Admin |
| GET | `/admin/users/{user_id}` | One user | Admin |
| PATCH | `/admin/users/{user_id}/status` | Activate or deactivate | Admin |
| PATCH | `/admin/users/{user_id}/role` | Change role | Admin |

### Lists

Every list accepts `limit` (1-100, default 10) and `skip`, and returns:

```json
{ "items": [], "total": 0, "limit": 10, "skip": 0 }
```

Task lists also accept:

| Parameter | Meaning |
| :--- | :--- |
| `status`, `priority` | Exact match |
| `assignee_id` | Exact match; ignored by `/tasks/my` |
| `due_after`, `due_before` | Due date range, inclusive |
| `search` | Case-insensitive text in the title |
| `sort_by` | `created_at` (default), `due_date` or `priority` |
| `order` | `desc` (default) or `asc`; tasks without a due date sort last |

Send dates with a UTC offset, for example `2030-01-31T17:00:00Z`. In a query string, write a `+` offset as `%2B`.

### Errors

Every error has the same shape. Validation errors (422) add an `errors` list with one entry per field.

```json
{
  "detail": "Task not found",
  "error_code": "TASK_NOT_FOUND",
  "status_code": 404
}
```

| Status | When |
| :--- | :--- |
| 400 | A business rule was broken: past due date, bad file type or size, inactive assignee |
| 401 | Missing, invalid or expired token; wrong email or password |
| 403 | Not an admin, read-only access, or a deactivated account |
| 404 | Does not exist, or is not yours |
| 409 | Email already registered |
| 422 | Input failed validation |
| 429 | Too many requests to an auth endpoint |
| 500 | Unexpected error; details go to the log only |

Each response carries an `X-Request-ID` header. Search the JSON logs for that value to find everything logged for the request.

## Testing

### Automated tests

The suite runs against real PostgreSQL. It creates a separate `taskapp_test` database with the Alembic migrations, so your development data is untouched.

```bash
docker compose up -d db
pytest
ruff check . && black --check . && mypy
```

Set `TEST_DATABASE_URL` to use another server. The database is dropped and recreated on each run, so its name must end in `_test`.

### Bruno collection

Create the admin account that the `Admin` folder logs in with, using the password in `bruno/environments/Local.bru`:

```bash
docker compose exec -e ADMIN_PASSWORD=Admin-pass-123 api python -m app.create_admin admin@example.com
```

Then either:

- **App:** choose *Open Collection*, select the `bruno` folder, pick the **Local** environment and run the collection.
- **Command line:** `cd bruno && npx @usebruno/cli run -r --env Local`

Run the folders in order, because later requests use IDs saved by earlier ones. Each run registers a new user, so it can be repeated. Leave a minute between full runs, or the auth rate limit answers with 429.

## Configuration

Settings come from environment variables or `.env`.

| Variable | Default | Purpose |
| :--- | :--- | :--- |
| `SECRET_KEY` | required | Signs the JWTs; at least 32 characters |
| `DATABASE_URL` | required | `postgresql+asyncpg://user:password@host:port/name` |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | `15` | Access token lifetime |
| `REFRESH_TOKEN_EXPIRE_DAYS` | `7` | Refresh token lifetime |
| `AUTH_RATE_LIMIT_PER_MINUTE` | `10` | Per client IP and auth endpoint |
| `CORS_ORIGINS` | `[]` | JSON list of allowed browser origins |
| `UPLOAD_DIR` | `uploads` | Where attachments are stored |
| `LOG_LEVEL` | `INFO` | Python log level |
| `SMTP_HOST` | empty | Empty means emails are logged, not sent |
| `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD` | `587`, empty, empty | SMTP connection |
| `SMTP_STARTTLS` | `true` | Encrypt the SMTP connection |
| `MAIL_FROM` | `noreply@taskapp.example.com` | Sender address |

## Design decisions

Where the requirement document was silent or needed adapting:

| Topic | Decision |
| :--- | :--- |
| Assignee rights | Assignees can view a task but not change it, following section 2.2 ("view assigned tasks") |
| Additional endpoints | Section 4 has no path for downloading a file (FR-FILE-05) or changing a role (FR-USER-04), so both were added |
| Additional table | `refresh_tokens` makes logout and rotation possible |
| Database | PostgreSQL only, in tests too, because priority sorting relies on its native enums |
| Password hashing | Uses `bcrypt` directly, because `passlib` is no longer maintained |
| Password length | At most 72 bytes, which is the bcrypt limit |
| Admin project list | `GET /projects` returns every project for admins |
| Self-protection | Admins cannot change their own role or status, so the last admin cannot be locked out |
| Uploads | The type is checked by file extension, and files are always served as downloads |

## Known limits

- The rate limiter counts per process. Move it to Redis before running several workers or replicas.
- After logout or a password change, an access token already issued keeps working until it expires, at most 15 minutes. Deactivating a user takes effect immediately.
- An email that fails to send is logged and not retried.
- The 10 MB limit is applied after the upload has been received. Also cap the request size at your reverse proxy.
- Files of soft-deleted tasks and projects stay on disk.
- The database password in `docker-compose.yml` is for development only.
- The 300 ms response time target (NFR-PERF-01) has not been load tested.
