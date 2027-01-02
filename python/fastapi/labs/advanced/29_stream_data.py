"""Stream text or bytes without building the whole body in memory.

https://fastapi.tiangolo.com/advanced/stream-data/
"""
from collections.abc import Iterable

from fastapi import FastAPI
from fastapi.responses import StreamingResponse
from fastapi.testclient import TestClient

app = FastAPI()


class CSVResponse(StreamingResponse):
    media_type = "text/csv"


@app.get("/export", response_class=CSVResponse)
def export(rows: int = 3) -> Iterable[str]:
    yield "id,square\n"
    for n in range(rows):
        yield f"{n},{n * n}\n"


def test_export():
    response = TestClient(app).get("/export")
    assert response.headers["content-type"].startswith("text/csv")
    assert response.text == "id,square\n0,0\n1,1\n2,4\n"
