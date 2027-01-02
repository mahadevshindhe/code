"""First steps: https://fastapi.tiangolo.com/tutorial/first-steps/"""
from fastapi import FastAPI
from fastapi.testclient import TestClient

app = FastAPI()


@app.get("/")
async def root():
    return {"message": "Hello World"}


def test_root():
    response = TestClient(app).get("/")
    assert response.status_code == 200
    assert response.json() == {"message": "Hello World"}
