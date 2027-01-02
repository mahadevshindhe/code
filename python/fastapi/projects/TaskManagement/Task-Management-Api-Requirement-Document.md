# Software Requirement Document (SRD)

## Project: Task Management API
### Built with Python FastAPI

| Field | Details |
| :--- | :--- |
| **Document Version** | 1.0 |
| **Date** | 31 December 2026 |
| **Status** | Draft for Learning / Development |
| **Project Type** | REST API Backend |
| **Tech Stack** | Python, FastAPI, PostgreSQL, SQLAlchemy, Alembic, JWT, Docker |

---

## 1. Introduction

### 1.1 Purpose
This document defines the functional and non-functional requirements for a Task Management API. The system allows users to register, create projects, manage tasks within projects, assign tasks, track status, upload attachments, and receive notifications.

This project is designed as a production-style learning project to master FastAPI, authentication, database design, testing, and deployment.

### 1.2 Scope
**In Scope:**
- User registration, login, and profile management
- JWT-based authentication and role-based authorization
- Project CRUD operations
- Task CRUD operations with status, priority, and due date
- Task assignment to users
- File upload for task attachments
- Filtering, sorting, searching, and pagination
- Background email notifications
- Admin user management
- API documentation via Swagger / OpenAPI
- Docker-based deployment

**Out of Scope (Phase 1):**
- Frontend / Mobile UI
- Real-time chat / WebSocket collaboration
- Payment / Subscription
- Third-party calendar integration
- AI-based task suggestion

### 1.3 Definitions

| Term | Meaning |
| :--- | :--- |
| **API** | Application Programming Interface |
| **JWT** | JSON Web Token for stateless authentication |
| **CRUD** | Create, Read, Update, Delete |
| **RBAC** | Role-Based Access Control |
| **Owner** | User who created a project/task |

---

## 2. Overall Description

### 2.1 Product Perspective
The system is a standalone backend REST API. Any frontend (React, Angular, Mobile App) can consume it. Data is stored in PostgreSQL. The API follows layered architecture:

```text
Client -> API Endpoints -> Services -> Repositories -> Database
```

### 2.2 User Roles

| Role | Description | Permissions |
| :--- | :--- | :--- |
| **Guest** | Unauthenticated user | Register, Login only |
| **User** | Registered user | Manage own profile, projects, and tasks; view assigned tasks |
| **Admin** | System administrator | All User permissions + manage all users, projects, and tasks |

### 2.3 Assumptions and Dependencies
- Python 3.11+ is available
- PostgreSQL 15+ is available
- Email service (SMTP) is available for notifications
- Client will store JWT securely

---

## 3. Functional Requirements

### 3.1 Authentication Module (AUTH)

| ID | Requirement | Priority |
| :--- | :--- | :--- |
| FR-AUTH-01 | User can register with name, email, and password | High |
| FR-AUTH-02 | Email must be unique and valid format | High |
| FR-AUTH-03 | Password must be minimum 8 characters and stored hashed (bcrypt) | High |
| FR-AUTH-04 | User can login with email and password and receive access + refresh token | High |
| FR-AUTH-05 | Access token expires in 15 minutes, refresh token in 7 days | High |
| FR-AUTH-06 | User can refresh access token using refresh token | Medium |
| FR-AUTH-07 | User can logout (refresh token invalidation) | Medium |
| FR-AUTH-08 | User can view and update own profile | High |
| FR-AUTH-09 | User can change password after verifying old password | Medium |
| FR-AUTH-10 | Invalid login returns 401 Unauthorized | High |

### 3.2 User Management Module (USER) - Admin Only

| ID | Requirement | Priority |
| :--- | :--- | :--- |
| FR-USER-01 | Admin can list all users with pagination | Medium |
| FR-USER-02 | Admin can view a specific user by ID | Medium |
| FR-USER-03 | Admin can activate / deactivate a user | Medium |
| FR-USER-04 | Admin can change user role (user/admin) | Low |
| FR-USER-05 | Non-admin access to admin APIs returns 403 Forbidden | High |

### 3.3 Project Module (PROJ)

| ID | Requirement | Priority |
| :--- | :--- | :--- |
| FR-PROJ-01 | Authenticated user can create a project with title and description | High |
| FR-PROJ-02 | User can list own projects with pagination | High |
| FR-PROJ-03 | User can view own project details | High |
| FR-PROJ-04 | User can update own project | High |
| FR-PROJ-05 | User can delete own project (soft delete preferred) | Medium |
| FR-PROJ-06 | User cannot access another user's project (return 404) | High |
| FR-PROJ-07 | Project title is required, max 200 characters | High |

### 3.4 Task Module (TASK)

| ID | Requirement | Priority |
| :--- | :--- | :--- |
| FR-TASK-01 | User can create task inside own project | High |
| FR-TASK-02 | Task fields: title, description, status, priority, due_date, assignee | High |
| FR-TASK-03 | Status values: `todo`, `in_progress`, `in_review`, `done`, `cancelled` | High |
| FR-TASK-04 | Priority values: `low`, `medium`, `high`, `critical` | High |
| FR-TASK-05 | User can list tasks by project | High |
| FR-TASK-06 | User can list tasks assigned to me | High |
| FR-TASK-07 | User can update task status / priority / assignee | High |
| FR-TASK-08 | User can delete own task | Medium |
| FR-TASK-09 | Filter tasks by status, priority, assignee, due date | Medium |
| FR-TASK-10 | Search tasks by title keyword | Medium |
| FR-TASK-11 | Sort tasks by created_at, due_date, priority | Medium |
| FR-TASK-12 | Pagination: `limit` and `skip` / `page` and `size` | High |
| FR-TASK-13 | Due date cannot be in the past on creation | Low |

### 3.5 Attachment Module (FILE)

| ID | Requirement | Priority |
| :--- | :--- | :--- |
| FR-FILE-01 | User can upload attachment to a task | Medium |
| FR-FILE-02 | Allowed types: pdf, png, jpg, jpeg, docx, xlsx, txt | Medium |
| FR-FILE-03 | Max file size: 10 MB | Medium |
| FR-FILE-04 | User can list attachments of a task | Medium |
| FR-FILE-05 | User can download / delete own attachment | Medium |

### 3.6 Notification Module (NOTIFY)

| ID | Requirement | Priority |
| :--- | :--- | :--- |
| FR-NOTIFY-01 | Email sent when task is assigned to a user | Medium |
| FR-NOTIFY-02 | Email sent when task status changes to done | Low |
| FR-NOTIFY-03 | Notification must run in background, not block API response | Medium |

### 3.7 System Module (SYS)

| ID | Requirement | Priority |
| :--- | :--- | :--- |
| FR-SYS-01 | Health check endpoint `GET /health` | High |
| FR-SYS-02 | API versioning prefix `/api/v1` | High |
| FR-SYS-03 | Swagger docs available at `/docs` | High |
| FR-SYS-04 | Consistent error response format | High |

**Standard Error Format:**
```json
{
  "detail": "Task not found",
  "error_code": "TASK_NOT_FOUND",
  "status_code": 404
}
```

---

## 4. API Endpoint Specification

### 4.1 Auth APIs
```text
POST   /api/v1/auth/register
POST   /api/v1/auth/login
POST   /api/v1/auth/refresh
POST   /api/v1/auth/logout
GET    /api/v1/auth/me
PATCH  /api/v1/auth/me
POST   /api/v1/auth/change-password
```

### 4.2 Project APIs
```text
POST   /api/v1/projects
GET    /api/v1/projects?limit=10&skip=0
GET    /api/v1/projects/{project_id}
PATCH  /api/v1/projects/{project_id}
DELETE /api/v1/projects/{project_id}
```

### 4.3 Task APIs
```text
POST   /api/v1/projects/{project_id}/tasks
GET    /api/v1/projects/{project_id}/tasks?status=todo&priority=high
GET    /api/v1/tasks/my
GET    /api/v1/tasks/{task_id}
PATCH  /api/v1/tasks/{task_id}
DELETE /api/v1/tasks/{task_id}
```

### 4.4 Attachment APIs
```text
POST   /api/v1/tasks/{task_id}/attachments
GET    /api/v1/tasks/{task_id}/attachments
DELETE /api/v1/tasks/{task_id}/attachments/{attachment_id}
```

### 4.5 Admin APIs
```text
GET    /api/v1/admin/users
GET    /api/v1/admin/users/{user_id}
PATCH  /api/v1/admin/users/{user_id}/status
```

### 4.6 HTTP Status Codes

| Code | Usage |
| :--- | :--- |
| 200 | Success |
| 201 | Resource created |
| 204 | Deleted successfully |
| 400 | Bad request / business rule violation |
| 401 | Unauthenticated |
| 403 | Forbidden / insufficient role |
| 404 | Resource not found / not owned |
| 409 | Conflict, e.g. email already exists |
| 422 | Validation error (Pydantic) |
| 500 | Internal server error |

---

## 5. Data Requirements

### 5.1 Entity Relationship

```text
User (1) ----< (N) Project
Project (1) ----< (N) Task
User (1) ----< (N) Task [as assignee]
Task (1) ----< (N) Attachment
User (1) ----< (N) Attachment [uploaded_by]
```

### 5.2 Tables

#### users
| Column | Type | Constraints |
| :--- | :--- | :--- |
| id | UUID / Integer | PK |
| name | String(100) | NOT NULL |
| email | String(255) | UNIQUE, NOT NULL, INDEX |
| hashed_password | String | NOT NULL |
| role | Enum(user, admin) | DEFAULT user |
| is_active | Boolean | DEFAULT true |
| created_at | DateTime | DEFAULT now |
| updated_at | DateTime | ON UPDATE now |

#### projects
| Column | Type | Constraints |
| :--- | :--- | :--- |
| id | UUID / Integer | PK |
| title | String(200) | NOT NULL |
| description | Text | NULL |
| owner_id | FK -> users.id | NOT NULL |
| created_at | DateTime | DEFAULT now |
| updated_at | DateTime | ON UPDATE now |

#### tasks
| Column | Type | Constraints |
| :--- | :--- | :--- |
| id | UUID / Integer | PK |
| title | String(200) | NOT NULL |
| description | Text | NULL |
| status | Enum | DEFAULT todo |
| priority | Enum | DEFAULT medium |
| due_date | DateTime | NULL |
| project_id | FK -> projects.id | NOT NULL |
| assignee_id | FK -> users.id | NULL |
| created_by | FK -> users.id | NOT NULL |
| created_at | DateTime | DEFAULT now |
| updated_at | DateTime | ON UPDATE now |

#### attachments
| Column | Type | Constraints |
| :--- | :--- | :--- |
| id | UUID / Integer | PK |
| file_name | String | NOT NULL |
| file_path | String | NOT NULL |
| file_size | Integer | NOT NULL |
| content_type | String | NOT NULL |
| task_id | FK -> tasks.id | NOT NULL |
| uploaded_by | FK -> users.id | NOT NULL |
| created_at | DateTime | DEFAULT now |

---

## 6. Non-Functional Requirements

### 6.1 Performance
- NFR-PERF-01: API response time < 300ms for normal CRUD (p95)
- NFR-PERF-02: Pagination mandatory for list APIs, max limit 100
- NFR-PERF-03: Database indexes on email, owner_id, project_id, assignee_id, status

### 6.2 Security
- NFR-SEC-01: Passwords hashed with bcrypt, never returned in API
- NFR-SEC-02: JWT secret stored in `.env`, never in code
- NFR-SEC-03: CORS configured for allowed origins only
- NFR-SEC-04: Input validation on all endpoints via Pydantic
- NFR-SEC-05: Ownership check on every project/task access
- NFR-SEC-06: Rate limiting on auth endpoints

### 6.3 Reliability & Maintainability
- NFR-REL-01: Layered architecture: endpoints / services / repositories
- NFR-REL-02: Database migrations via Alembic only
- NFR-REL-03: Structured logging with request ID
- NFR-REL-04: Global exception handler, no stack trace leaked to client

### 6.4 Scalability
- NFR-SCALE-01: Stateless API (JWT), can run multiple workers
- NFR-SCALE-02: Dockerized deployment with docker-compose
- NFR-SCALE-03: Background tasks separated from request cycle

### 6.5 Usability / Developer Experience
- NFR-UX-01: OpenAPI docs auto-generated and accurate
- NFR-UX-02: Consistent naming: plural nouns, snake_case fields
- NFR-UX-03: Example requests in Swagger for main endpoints

---

## 7. Technical Requirements

| Area | Requirement |
| :--- | :--- |
| Language | Python 3.11+ |
| Framework | FastAPI (`fastapi[standard]`) |
| Server | Uvicorn via FastAPI CLI (`fastapi dev` / `fastapi run`) |
| Validation | Pydantic v2, pydantic-settings |
| ORM | SQLAlchemy 2.0 |
| Migration | Alembic |
| Database | PostgreSQL 15+ (SQLite only for initial learning) |
| Auth | JWT (python-jose / PyJWT), bcrypt (passlib) |
| Testing | pytest, httpx / TestClient |
| Linting | ruff, black, mypy |
| Deployment | Docker, docker-compose |
| Config | `.env` file, never commit secrets |

### Project Structure
```text
app/
  main.py
  core/          # config, security, dependencies
  db/            # session, base
  models/        # SQLAlchemy models
  schemas/       # Pydantic schemas
  api/v1/        # endpoints, router
  services/      # business logic
  repositories/  # DB queries
tests/
.env
Dockerfile
docker-compose.yml
requirements.txt
```

---

## 8. Validation Rules Summary

- Email: valid format, unique
- Password: min 8 chars
- Project/Task title: required, 1-200 chars, trimmed
- Status/Priority: only allowed enum values
- File: max 10 MB, allowed extensions only
- Pagination: limit 1-100, skip >= 0

---

## 9. Acceptance Criteria

The project is considered complete when:

- [ ] User can register, login, and access protected APIs with JWT
- [ ] User can CRUD own projects and tasks, cannot access others' data
- [ ] Task filtering, search, sorting, and pagination work
- [ ] Admin can list and deactivate users, normal user cannot
- [ ] File upload validates type and size
- [ ] All APIs documented in `/docs` and return correct status codes
- [ ] Alembic migrations run cleanly on fresh database
- [ ] pytest test suite passes for auth, projects, and tasks
- [ ] App runs via `fastapi dev main.py` and via Docker

---

## 10. Future Enhancements (Phase 2)

- Comments on tasks
- Task labels / tags
- Project members with roles (owner, editor, viewer)
- Redis caching and Celery background jobs
- WebSocket real-time updates
- Audit log / activity history
- Forgot password via email OTP / link

---

## 11. Risks

| Risk | Mitigation |
| :--- | :--- |
| JWT token leakage | Short access token expiry, refresh rotation |
| SQL injection | Use SQLAlchemy ORM, never raw string queries |
| Large file upload abuse | Size/type validation, rate limiting |
| Data loss on delete | Soft delete for projects/tasks |

---

*End of Document*
