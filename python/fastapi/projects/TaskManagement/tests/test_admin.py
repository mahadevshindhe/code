import uuid

from tests.conftest import API, PASSWORD

USERS = f"{API}/admin/users"


def test_non_admin_is_forbidden(client, owner):
    calls = [
        ("GET", USERS),
        ("GET", f"{USERS}/{owner.id}"),
        ("PATCH", f"{USERS}/{owner.id}/status"),
        ("PATCH", f"{USERS}/{owner.id}/role"),
    ]
    for method, url in calls:
        response = client.request(method, url, json={}, headers=owner.headers)
        assert (response.status_code, response.json()["error_code"]) == (403, "ADMIN_REQUIRED")
        assert client.request(method, url, json={}).status_code == 401


def test_list_and_view(client, admin, owner):
    page = client.get(f"{USERS}?limit=1", headers=admin.headers).json()
    assert (len(page["items"]), page["total"]) == (1, 2)
    assert client.get(f"{USERS}/{owner.id}", headers=admin.headers).json()["email"] == owner.email
    assert client.get(f"{USERS}/{uuid.uuid4()}", headers=admin.headers).status_code == 404


def test_deactivation_locks_user_out_until_reactivated(client, admin, owner):
    def set_active(value):
        url = f"{USERS}/{owner.id}/status"
        return client.patch(url, json={"is_active": value}, headers=admin.headers)

    def login():
        body = {"email": owner.email, "password": PASSWORD}
        return client.post(f"{API}/auth/login", json=body).status_code

    assert set_active(False).json()["is_active"] is False
    assert client.get(f"{API}/auth/me", headers=owner.headers).status_code == 403
    refreshed = client.post(f"{API}/auth/refresh", json={"refresh_token": owner.refresh_token})
    assert refreshed.status_code == 401
    assert login() == 403
    set_active(True)
    assert login() == 200


def test_role_change_and_self_protection(client, admin, owner):
    role = {"role": "admin"}
    client.patch(f"{USERS}/{owner.id}/role", json=role, headers=admin.headers)
    assert client.get(USERS, headers=owner.headers).status_code == 200
    for path, body in (("role", {"role": "user"}), ("status", {"is_active": False})):
        response = client.patch(f"{USERS}/{admin.id}/{path}", json=body, headers=admin.headers)
        assert response.json()["error_code"] == "CANNOT_MODIFY_SELF"
