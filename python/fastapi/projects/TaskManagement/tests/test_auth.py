import uuid
from datetime import timedelta

import pytest

from app.core.config import settings
from app.core.security import create_token
from tests.conftest import API, PASSWORD


def test_register_normalises_email_and_hides_password(client):
    body = {"name": "  Asha ", "email": "Asha@Example.com", "password": PASSWORD}
    response = client.post(f"{API}/auth/register", json=body)
    assert response.status_code == 201
    user = response.json()
    assert (user["name"], user["email"], user["role"]) == ("Asha", "asha@example.com", "user")
    assert "password" not in response.text

    duplicate = client.post(f"{API}/auth/register", json=body | {"email": "ASHA@example.com"})
    assert duplicate.status_code == 409
    assert duplicate.json() == {
        "detail": "Email is already registered",
        "error_code": "EMAIL_ALREADY_EXISTS",
        "status_code": 409,
    }


@pytest.mark.parametrize(
    "change",
    [
        {"email": "nope"},
        {"password": "short"},
        {"password": "x" * 73},
        {"name": "   "},
        {"name": "a\x00b"},
    ],
)
def test_register_validation_does_not_echo_input(client, change):
    body = {"name": "A", "email": "a@example.com", "password": PASSWORD} | change
    response = client.post(f"{API}/auth/register", json=body)
    assert response.status_code == 422
    assert response.json()["error_code"] == "VALIDATION_ERROR"
    assert body["password"] not in response.text


def test_login_failures_look_the_same(client, owner):
    wrong = client.post(f"{API}/auth/login", json={"email": owner.email, "password": "wrong-one"})
    unknown = client.post(
        f"{API}/auth/login", json={"email": "x@example.com", "password": "wrong-one"}
    )
    assert wrong.status_code == unknown.status_code == 401
    assert wrong.json() == unknown.json()


def test_token_lifetimes_follow_the_requirements():
    assert settings.access_token_expire_minutes == 15
    assert settings.refresh_token_expire_days == 7


def test_bad_tokens_are_rejected(client, owner):
    expired = create_token(uuid.UUID(owner.id), "access", timedelta(seconds=-1))
    for token in ("garbage", expired, owner.refresh_token):
        response = client.get(f"{API}/auth/me", headers={"Authorization": f"Bearer {token}"})
        assert response.status_code == 401
        assert response.json()["error_code"] == "INVALID_TOKEN"
    assert client.get(f"{API}/auth/me").json()["error_code"] == "NOT_AUTHENTICATED"


def _refresh(client, token):
    return client.post(f"{API}/auth/refresh", json={"refresh_token": token})


def test_refresh_rotates_and_reuse_ends_every_session(client, owner):
    first = _refresh(client, owner.refresh_token)
    assert first.status_code == 200
    assert _refresh(client, owner.refresh_token).json()["error_code"] == "TOKEN_REVOKED"
    assert _refresh(client, first.json()["refresh_token"]).status_code == 401


def test_logout_revokes_refresh_token(client, owner, other):
    body = {"refresh_token": owner.refresh_token}
    assert client.post(f"{API}/auth/logout", json=body, headers=other.headers).status_code == 401
    assert client.post(f"{API}/auth/logout", json=body, headers=owner.headers).status_code == 204
    assert _refresh(client, owner.refresh_token).status_code == 401


def test_update_profile(client, owner, other):
    def patch(body):
        return client.patch(f"{API}/auth/me", json=body, headers=owner.headers)

    assert patch({"name": "New"}).json()["name"] == "New"
    assert patch({"email": other.email}).status_code == 409
    assert patch({"name": None}).status_code == 422
    assert patch({"role": "admin"}).json()["role"] == "user"


def test_change_password(client, owner):
    def change(old):
        body = {"old_password": old, "new_password": "An0ther-pass"}
        return client.post(f"{API}/auth/change-password", json=body, headers=owner.headers)

    def login(password):
        body = {"email": owner.email, "password": password}
        return client.post(f"{API}/auth/login", json=body).status_code

    assert change("wrong-one").status_code == 400
    assert change(PASSWORD).status_code == 204
    assert _refresh(client, owner.refresh_token).status_code == 401
    assert (login(PASSWORD), login("An0ther-pass")) == (401, 200)
