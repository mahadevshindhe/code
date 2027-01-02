"""Do work after the response has been sent.

https://fastapi.tiangolo.com/tutorial/background-tasks/

Tasks run in this process and are lost if it stops: use a job queue for work that matters.
"""
from fastapi import BackgroundTasks, FastAPI
from fastapi.testclient import TestClient

app = FastAPI()
outbox: list[str] = []


def send_email(to: str):
    outbox.append(f"Welcome {to}")


@app.post("/signup", status_code=202)
async def signup(email: str, tasks: BackgroundTasks):
    tasks.add_task(send_email, email)
    return {"queued": len(outbox)}


def test_task_runs_after_response():
    outbox.clear()
    response = TestClient(app).post("/signup?email=a@example.com")
    assert response.json() == {"queued": 0}  # not sent yet when the response was built
    assert outbox == ["Welcome a@example.com"]
