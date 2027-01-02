import pytest

from app.services.attachment_service import MAX_FILE_SIZE
from tests.conftest import API


@pytest.fixture
def url(make_task, other):
    return f"{API}/tasks/{make_task(assignee_id=other.id)['id']}/attachments"


def upload(client, url, user, name="notes.txt", content=b"hello"):
    files = {"file": (name, content, "text/html")}
    return client.post(url, files=files, headers=user.headers)


def test_upload_list_download_delete(client, owner, other, make_user, url, tmp_path):
    response = upload(client, url, other, name="..\\..\\evil/notes.TXT")
    assert response.status_code == 201
    item = response.json()
    assert (item["file_name"], item["file_size"]) == ("notes.TXT", 5)
    assert item["content_type"] == "text/plain"  # not the text/html the client claimed
    assert "file_path" not in item
    assert len(list(tmp_path.iterdir())) == 1

    assert client.get(url, headers=owner.headers).json()["items"] == [item]
    item_url = f"{url}/{item['id']}"
    download = client.get(item_url, headers=owner.headers)
    assert download.content == b"hello"
    assert download.headers["content-disposition"].startswith("attachment")

    stranger = make_user()
    assert client.get(item_url, headers=stranger.headers).status_code == 404
    assert client.get(url, headers=stranger.headers).status_code == 404
    assert client.delete(item_url, headers=owner.headers).json()["error_code"] == "NOT_UPLOADER"
    assert client.delete(item_url, headers=other.headers).status_code == 204
    assert list(tmp_path.iterdir()) == []


def test_type_and_size_limits(client, owner, url, tmp_path):
    for name in ("run.exe", "page.html", "noextension", "photo.png.svg"):
        error = upload(client, url, owner, name=name)
        assert (error.status_code, error.json()["error_code"]) == (400, "FILE_TYPE_NOT_ALLOWED")

    too_big = upload(client, url, owner, content=b"x" * (MAX_FILE_SIZE + 1))
    assert (too_big.status_code, too_big.json()["error_code"]) == (400, "FILE_TOO_LARGE")
    assert list(tmp_path.iterdir()) == []
    assert upload(client, url, owner, content=b"x" * MAX_FILE_SIZE).status_code == 201
