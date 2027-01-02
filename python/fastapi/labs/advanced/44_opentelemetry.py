"""Trace requests. FastAPI creates the spans, you choose where they go.

https://fastapi.tiangolo.com/advanced/opentelemetry/

Run it and call /items/1: the spans are printed in the terminal.
"""
from fastapi import FastAPI
from fastapi.testclient import TestClient
from opentelemetry.sdk.trace import TracerProvider
from opentelemetry.sdk.trace.export import BatchSpanProcessor, ConsoleSpanExporter, SimpleSpanProcessor
from opentelemetry.sdk.trace.export.in_memory_span_exporter import InMemorySpanExporter


def create_app(processor) -> FastAPI:
    provider = TracerProvider()
    provider.add_span_processor(processor)
    app = FastAPI(telemetry={"tracer_provider": provider})

    @app.get("/items/{item_id}")
    async def read_item(item_id: int):
        return {"item_id": item_id}

    return app


app = create_app(BatchSpanProcessor(ConsoleSpanExporter()))


def test_request_creates_span():
    exporter = InMemorySpanExporter()
    TestClient(create_app(SimpleSpanProcessor(exporter))).get("/items/1")
    assert "GET /items/{item_id}" in [span.name for span in exporter.get_finished_spans()]
