import json
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request

import pytest
from conftest import APPS
from lab09_production import clamp_count


@pytest.mark.parametrize("raw, expected", [
    (3, 3), (99, 5), (-1, 0), (2.9, 2), (None, 0), ("3", 0), (True, 0), ({"x": 1}, 0), (float("inf"), 5)])
def test_component_value_is_validated(raw, expected):
    assert clamp_count(raw, 5) == expected


def elapsed(app, parallel):
    app.toggle(key="parallel").set_value(parallel)
    app.slider(key="seconds").set_value(1.0)
    start = time.perf_counter()
    app.run()
    assert not app.exception
    assert [m.label for m in app.metric] == ["Sales", "Stock", "Orders"]
    return time.perf_counter() - start


def test_parallel_fragments_overlap(open_app):
    app = open_app("lab09_production.py").run()
    assert elapsed(app, parallel=False) >= 3
    assert elapsed(app, parallel=True) < 2


def test_health_endpoint_on_a_real_server():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    server = subprocess.Popen(
        [sys.executable, "-m", "streamlit", "run", str(APPS / "lab09_server.py"), "--server.headless=true",
         "--server.address=127.0.0.1", f"--server.port={port}"],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(120):   # up to 60 s: a cold start on Windows is slow
            assert server.poll() is None, "server exited"
            try:
                with urllib.request.urlopen(f"http://127.0.0.1:{port}/healthz", timeout=2) as r:
                    assert json.load(r) == {"status": "ok"}
                    return
            except (urllib.error.URLError, TimeoutError):
                time.sleep(0.5)
        pytest.fail("server never became healthy")
    finally:
        server.terminate()
        server.wait(timeout=10)
