import uuid

import pytest

from tests.conftest import API

FUTURE = "2099-01-01T00:00:00Z"


def test_crud_and_defaults(client, owner, make_task):
    task = make_task(due_date=FUTURE)
    assert (task["status"], task["priority"], task["created_by"]) == ("todo", "medium", owner.id)
    url = f"{API}/tasks/{task['id']}"

    body = {"status": "in_review", "priority": "critical", "due_date": None}
    updated = client.patch(url, json=body, headers=owner.headers).json()
    assert {k: updated[k] for k in body} == body

    assert client.patch(url, json={"status": "nope"}, headers=owner.headers).status_code == 422
    assert client.patch(url, json={"status": None}, headers=owner.headers).status_code == 422
    assert client.delete(url, headers=owner.headers).status_code == 204
    assert client.get(url, headers=owner.headers).json() == {
        "detail": "Task not found",
        "error_code": "TASK_NOT_FOUND",
        "status_code": 404,
    }


def test_creation_rules(client, owner, project):
    def create(**fields):
        body = {"title": "T", **fields}
        url = f"{API}/projects/{project['id']}/tasks"
        return client.post(url, json=body, headers=owner.headers).json()

    assert create(due_date="2020-01-01T00:00:00Z")["error_code"] == "DUE_DATE_IN_PAST"
    assert create(due_date="2099-01-01T00:00:00")["error_code"] == "VALIDATION_ERROR"
    assert create(assignee_id=str(uuid.uuid4()))["error_code"] == "INVALID_ASSIGNEE"


def test_access_for_assignee_stranger_and_admin(client, owner, other, admin, make_user, make_task):
    task = make_task(assignee_id=other.id)
    make_task("unassigned")
    url = f"{API}/tasks/{task['id']}"
    stranger = make_user()

    def patch(user):
        return client.patch(url, json={"title": "x"}, headers=user.headers).status_code

    assert client.get(url, headers=other.headers).status_code == 200
    assert client.get(url, headers=stranger.headers).status_code == 404
    assert (patch(other), patch(stranger), patch(admin), patch(owner)) == (403, 404, 200, 200)
    assert client.delete(url, headers=other.headers).status_code == 403

    # The assignee_id filter must not widen "my tasks" to someone else's.
    for user, total in ((other, 1), (owner, 0)):
        page = client.get(f"{API}/tasks/my?assignee_id={other.id}", headers=user.headers).json()
        assert page["total"] == total


def test_deleting_project_hides_its_tasks(client, owner, other, project, make_task):
    task = make_task(assignee_id=other.id)
    client.delete(f"{API}/projects/{project['id']}", headers=owner.headers)
    assert client.get(f"{API}/tasks/{task['id']}", headers=other.headers).status_code == 404
    assert client.get(f"{API}/tasks/my", headers=other.headers).json()["total"] == 0


@pytest.mark.parametrize(
    ("query", "expected"),
    [
        ("status=done", ["b"]),
        ("priority=low", ["A 100%"]),
        ("search=a", ["A 100%"]),
        ("search=%25", ["A 100%"]),  # % is a literal, not a wildcard
        ("due_before=2098-01-01T00:00:00Z", ["b"]),
        ("due_after=2098-01-01T00:00:00Z", ["A 100%"]),
        ("sort_by=priority&order=desc", ["c", "b", "A 100%"]),
        ("sort_by=priority&order=asc", ["A 100%", "b", "c"]),
        ("sort_by=due_date&order=asc", ["b", "A 100%", "c"]),
        ("sort_by=due_date&order=desc", ["A 100%", "b", "c"]),
        ("sort_by=created_at&order=asc&limit=1&skip=1", ["b"]),
        ("status=done&priority=low", []),
    ],
)
def test_filter_search_sort(client, owner, project, make_task, query, expected):
    make_task("A 100%", priority="low", due_date=FUTURE)
    make_task("b", priority="high", status="done", due_date="2090-01-01T00:00:00Z")
    make_task("c", priority="critical")
    url = f"{API}/projects/{project['id']}/tasks?{query}"
    page = client.get(url, headers=owner.headers).json()
    assert [t["title"] for t in page["items"]] == expected


def test_filter_by_assignee(client, owner, other, project, make_task):
    make_task("mine", assignee_id=other.id)
    make_task("nobody")
    url = f"{API}/projects/{project['id']}/tasks?assignee_id={other.id}"
    assert client.get(url, headers=owner.headers).json()["total"] == 1


def test_emails(client, owner, other, make_task, outbox):
    task = make_task("Ship", assignee_id=other.id)
    assert outbox == [(other.email, "Task assigned to you: Ship")]
    outbox.clear()

    def patch(body):
        client.patch(f"{API}/tasks/{task['id']}", json=body, headers=owner.headers)

    patch({"assignee_id": other.id, "priority": "low"})  # same assignee: nothing to announce
    assert outbox == []
    patch({"status": "done"})
    assert sorted(outbox) == sorted(
        (email, "Task completed: Ship") for email in (owner.email, other.email)
    )
    outbox.clear()
    patch({"status": "done"})  # already done
    assert outbox == []
