import logging

from fastapi import FastAPI, Request, status
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException

from app.core.logging import request_id_var

logger = logging.getLogger(__name__)


class AppError(Exception):
    """Base for expected failures; rendered in the standard error format."""

    status_code = status.HTTP_400_BAD_REQUEST

    def __init__(self, detail: str, error_code: str) -> None:
        super().__init__(detail)
        self.detail = detail
        self.error_code = error_code


class BadRequestError(AppError):
    pass


class UnauthorizedError(AppError):
    status_code = status.HTTP_401_UNAUTHORIZED


class ForbiddenError(AppError):
    status_code = status.HTTP_403_FORBIDDEN


class NotFoundError(AppError):
    status_code = status.HTTP_404_NOT_FOUND


class ConflictError(AppError):
    status_code = status.HTTP_409_CONFLICT


class RateLimitedError(AppError):
    status_code = status.HTTP_429_TOO_MANY_REQUESTS


def _error(
    status_code: int,
    detail: str,
    error_code: str,
    headers: dict[str, str] | None = None,
    **extra: object,
) -> JSONResponse:
    body = {"detail": detail, "error_code": error_code, "status_code": status_code, **extra}
    return JSONResponse(body, status_code=status_code, headers=headers)


def register_exception_handlers(app: FastAPI) -> None:
    @app.exception_handler(AppError)
    async def handle_app_error(_: Request, exc: AppError) -> JSONResponse:
        headers = {401: {"WWW-Authenticate": "Bearer"}, 429: {"Retry-After": "60"}}
        return _error(exc.status_code, exc.detail, exc.error_code, headers.get(exc.status_code))

    @app.exception_handler(HTTPException)
    async def handle_http_exception(_: Request, exc: HTTPException) -> JSONResponse:
        headers = dict(exc.headers) if exc.headers else None
        return _error(exc.status_code, str(exc.detail), f"HTTP_{exc.status_code}", headers)

    @app.exception_handler(RequestValidationError)
    async def handle_validation_error(_: Request, exc: RequestValidationError) -> JSONResponse:
        # Pydantic's "input" is dropped on purpose: it would echo submitted passwords.
        errors = [
            {"field": ".".join(str(part) for part in e["loc"]), "message": e["msg"]}
            for e in exc.errors()
        ]
        return _error(422, "Validation failed", "VALIDATION_ERROR", errors=errors)

    @app.exception_handler(Exception)
    async def handle_unexpected(_: Request, exc: Exception) -> JSONResponse:
        logger.error("Unhandled exception", exc_info=exc)
        # This response bypasses RequestLogMiddleware, so it needs the header set here.
        headers = {"X-Request-ID": request_id_var.get() or ""}
        return _error(500, "Internal server error", "INTERNAL_SERVER_ERROR", headers)
