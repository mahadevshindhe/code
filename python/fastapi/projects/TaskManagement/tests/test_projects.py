import pytest

from tests.conftest import API


def test_crud(client, owner, project):
    url = f"{API}/projects/{project['id']}"
    assert client.get(url, headers=owner.headers).json() == project

    updated = client.patch(url, json={"description": "d"}, headers=owner.headers).json()
    assert (updated["title"], updated["description"]) == ("P", "d")
    assert updated["updated_at"] > project["updated_at"]

    assert client.delete(url, headers=owner.headers).status_code == 204
    assert client.get(url, headers=owner.headers).json()["error_code"] == "PROJECT_NOT_FOUND"
    assert client.get(f"{API}/projects", headers=owner.headers).json()["total"] == 0


def test_other_users_get_404(client, other, project):
    url = f"{API}/projects/{project['id']}"
    for response in (
        client.get(url, headers=other.headers),
        client.patch(url, json={"title": "x"}, headers=other.headers),
        client.delete(url, headers=other.headers),
        client.get(f"{url}/tasks", headers=other.headers),
        client.post(f"{url}/tasks", json={"title": "x"}, headers=other.headers),
    ):
        assert response.status_code == 404
    assert client.get(f"{API}/projects", headers=other.headers).json()["total"] == 0


def test_admin_can_manage_any_project(client, admin, project):
    url = f"{API}/projects/{project['id']}"
    assert client.patch(url, json={"title": "x"}, headers=admin.headers).status_code == 200
    assert client.get(f"{API}/projects", headers=admin.headers).json()["total"] == 1


@pytest.mark.parametrize("title", ["", "   ", "x" * 201, None])
def test_title_validation(client, owner, project, title):
    body = {"title": title}
    url = f"{API}/projects"
    assert client.post(url, json=body, headers=owner.headers).status_code == 422
    patched = client.patch(f"{url}/{project['id']}", json=body, headers=owner.headers)
    assert patched.status_code == 422


def test_pagination(client, owner):
    for n in range(3):
        client.post(f"{API}/projects", json={"title": str(n)}, headers=owner.headers)
    page = client.get(f"{API}/projects?limit=2&skip=1", headers=owner.headers).json()
    assert [p["title"] for p in page["items"]] == ["1", "0"]
    assert (page["total"], page["limit"], page["skip"]) == (3, 2, 1)
    for query in ("limit=0", "limit=101", "skip=-1"):
        assert client.get(f"{API}/projects?{query}", headers=owner.headers).status_code == 422
