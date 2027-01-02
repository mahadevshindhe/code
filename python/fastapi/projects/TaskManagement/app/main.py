from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.api import health
from app.api.v1.router import api_router
from app.core.config import settings
from app.core.exceptions import register_exception_handlers
from app.core.logging import RequestLogMiddleware, configure_logging
from app.db.session import engine
from app.schemas.common import ErrorResponse


@asynccontextmanager
async def lifespan(_: FastAPI) -> AsyncIterator[None]:
    configure_logging(settings.log_level)
    yield
    await engine.dispose()


app = FastAPI(
    title="Task Management API",
    version="1.0.0",
    description="Projects, tasks, assignments, attachments and notifications.",
    lifespan=lifespan,
    responses={422: {"model": ErrorResponse, "description": "Validation error"}},
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origins,
    allow_methods=["*"],
    allow_headers=["*"],
    expose_headers=["X-Request-ID"],
)
app.add_middleware(RequestLogMiddleware)
register_exception_handlers(app)

app.include_router(health.router)
app.include_router(api_router, prefix="/api/v1")
