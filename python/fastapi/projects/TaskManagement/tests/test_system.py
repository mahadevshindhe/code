import io
import json
import logging

from alembic import command

from app.core.config import settings
from app.core.logging import JsonFormatter
from app.services import project_service
from tests.conftest import API


def test_health_docs_and_request_id(client):
    response = client.get("/health", headers={"X-Request-ID": "abc-123"})
    assert response.json() == {"status": "ok"}
    assert response.headers["x-request-id"] == "abc-123"
    assert client.get("/health", headers={"X-Request-ID": "bad id"}).headers[
        "x-request-id"
    ] not in ("", "bad id")
    assert client.get("/docs").status_code == 200


def test_openapi_documents_the_real_validation_error(client):
    schema = client.get("/openapi.json").json()
    assert "HTTPValidationError" not in json.dumps(schema)


def test_framework_errors_use_the_standard_format(client):
    assert client.get("/nope").json() == {
        "detail": "Not Found",
        "error_code": "HTTP_404",
        "status_code": 404,
    }
    assert client.put("/health").json()["status_code"] == 405


def test_unexpected_error_leaks_nothing(client, owner, monkeypatch):
    async def boom(*_):
        raise RuntimeError("secret internals")

    stream = io.StringIO()
    handler = logging.StreamHandler(stream)
    handler.setFormatter(JsonFormatter())
    logger = logging.getLogger("app.core.exceptions")
    logger.addHandler(handler)
    monkeypatch.setattr(project_service, "list_projects", boom)
    try:
        response = client.get(f"{API}/projects", headers=owner.headers)
    finally:
        logger.removeHandler(handler)

    assert response.json() == {
        "detail": "Internal server error",
        "error_code": "INTERNAL_SERVER_ERROR",
        "status_code": 500,
    }
    entry = json.loads(stream.getvalue())
    assert "secret internals" in entry["exception"]
    assert entry["request_id"] == response.headers["x-request-id"]


def test_cors_allows_only_configured_origins(client):
    def allowed(origin):
        headers = client.get("/health", headers={"Origin": origin}).headers
        return headers.get("access-control-allow-origin")

    assert allowed("http://allowed.example") == "http://allowed.example"
    assert allowed("http://evil.example") is None


def test_auth_endpoints_are_rate_limited(client, monkeypatch):
    monkeypatch.setattr(settings, "auth_rate_limit_per_minute", 0)
    response = client.post(f"{API}/auth/login", json={"email": "a@example.com", "password": "x"})
    assert (response.status_code, response.json()["error_code"]) == (429, "RATE_LIMITED")
    assert response.headers["retry-after"] == "60"


def test_models_match_migrations(client, alembic_config):
    command.check(alembic_config)  # raises if a model change has no migration
