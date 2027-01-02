"""Tests run against a real PostgreSQL database whose schema is built by Alembic.

Start one with `docker compose up -d db`, or point TEST_DATABASE_URL elsewhere.
"""

import asyncio
import os
import uuid
from collections.abc import Callable, Iterator
from dataclasses import dataclass
from pathlib import Path

import asyncpg
import pytest
from sqlalchemy import make_url

TEST_URL = make_url(
    os.getenv(
        "TEST_DATABASE_URL", "postgresql+asyncpg://taskapp:taskapp@localhost:5432/taskapp_test"
    )
)
# Every table is truncated between tests, so refuse anything that is not clearly a test database.
assert TEST_URL.database and TEST_URL.database.endswith("_test"), "database must end in _test"

# Set before the app is imported: settings are read at import time.
os.environ.update(
    DATABASE_URL=TEST_URL.render_as_string(hide_password=False),
    SECRET_KEY="test-secret-key-that-is-long-enough-for-hs256",
    AUTH_RATE_LIMIT_PER_MINUTE="100000",
    CORS_ORIGINS='["http://allowed.example"]',
    SMTP_HOST="",
)

from alembic.config import Config  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402
from sqlalchemy import text, update  # noqa: E402

from alembic import command  # noqa: E402
from app.core import security  # noqa: E402
from app.core.config import settings  # noqa: E402
from app.db.base import Base  # noqa: E402
from app.db.session import SessionLocal  # noqa: E402
from app.main import app  # noqa: E402
from app.models import User, UserRole  # noqa: E402
from app.services import notification_service  # noqa: E402

API = "/api/v1"
PASSWORD = "S3cret-pass"


@dataclass
class Account:
    id: str
    email: str
    headers: dict[str, str]
    refresh_token: str


async def _recreate_database() -> None:
    server = TEST_URL.set(drivername="postgresql", database="postgres")
    connection = await asyncpg.connect(server.render_as_string(hide_password=False))
    await connection.execute(f'DROP DATABASE IF EXISTS "{TEST_URL.database}" WITH (FORCE)')
    await connection.execute(f'CREATE DATABASE "{TEST_URL.database}"')
    await connection.close()


async def _truncate() -> None:
    tables = ", ".join(Base.metadata.tables)
    async with SessionLocal() as session:
        await session.execute(text(f"TRUNCATE {tables}"))
        await session.commit()


async def _make_admin(email: str) -> None:
    async with SessionLocal() as session:
        await session.execute(update(User).where(User.email == email).values(role=UserRole.ADMIN))
        await session.commit()


@pytest.fixture(scope="session")
def alembic_config() -> Config:
    return Config(Path(__file__).parent.parent / "alembic.ini")


@pytest.fixture(scope="session")
def app_client(alembic_config: Config) -> Iterator[TestClient]:
    asyncio.run(_recreate_database())
    command.upgrade(alembic_config, "head")
    security.BCRYPT_ROUNDS = 4  # the minimum, to keep the suite fast
    with TestClient(app, raise_server_exceptions=False) as client:
        yield client


@pytest.fixture
def client(app_client: TestClient, tmp_path: Path, monkeypatch) -> TestClient:
    monkeypatch.setattr(settings, "upload_dir", tmp_path)
    app_client.portal.call(_truncate)
    return app_client


@pytest.fixture
def make_user(client: TestClient) -> Callable[..., Account]:
    def _make(name: str = "User", admin: bool = False) -> Account:
        email = f"{uuid.uuid4().hex}@example.com"
        body = {"name": name, "email": email, "password": PASSWORD}
        user = client.post(f"{API}/auth/register", json=body).json()
        if admin:
            client.portal.call(_make_admin, email)
        tokens = client.post(
            f"{API}/auth/login", json={"email": email, "password": PASSWORD}
        ).json()
        headers = {"Authorization": f"Bearer {tokens['access_token']}"}
        return Account(user["id"], email, headers, tokens["refresh_token"])

    return _make


@pytest.fixture
def owner(make_user) -> Account:
    return make_user("Owner")


@pytest.fixture
def other(make_user) -> Account:
    return make_user("Other")


@pytest.fixture
def admin(make_user) -> Account:
    return make_user("Admin", admin=True)


@pytest.fixture
def project(client: TestClient, owner: Account) -> dict:
    return client.post(f"{API}/projects", json={"title": "P"}, headers=owner.headers).json()


@pytest.fixture
def make_task(client: TestClient, owner: Account, project: dict) -> Callable[..., dict]:
    def _make(title: str = "T", **fields) -> dict:
        response = client.post(
            f"{API}/projects/{project['id']}/tasks",
            json={"title": title, **fields},
            headers=owner.headers,
        )
        assert response.status_code == 201, response.text
        return response.json()

    return _make


@pytest.fixture
def outbox(monkeypatch) -> list[tuple[str, str]]:
    sent: list[tuple[str, str]] = []
    monkeypatch.setattr(
        notification_service, "_send", lambda to, subject, body: sent.append((to, subject))
    )
    return sent
