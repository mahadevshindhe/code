"""Lab 09 - The same app inside an ASGI server with a health endpoint and error reporting.

Run: streamlit run apps/lab09_server.py      then open /healthz
"""
import logging

import streamlit as st
from starlette.responses import JSONResponse
from starlette.routing import Route

log = logging.getLogger("lab09")


async def healthz(request) -> JSONResponse:
    return JSONResponse({"status": "ok"})


def report(exc: Exception) -> bool:
    log.error("script failed", exc_info=exc)   # full details to the logs...
    st.error("Something went wrong. We've been notified.")
    return True                                # ...and no traceback in the browser


app = st.App("lab09_production.py", routes=[Route("/healthz", healthz)], on_script_error=report)
