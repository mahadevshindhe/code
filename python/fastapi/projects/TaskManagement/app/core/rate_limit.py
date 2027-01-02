import time

from fastapi import Request

from app.core.config import settings
from app.core.exceptions import RateLimitedError

_hits: dict[tuple[str, str], int] = {}
_window = 0


async def limit_auth_requests(request: Request) -> None:
    """Fixed one-minute window per client IP and path."""
    # shortcut: counts live in this process, move to Redis when running several workers.
    global _window
    window = int(time.time() // 60)
    if window != _window:
        _hits.clear()
        _window = window
    key = (request.client.host if request.client else "unknown", request.url.path)
    _hits[key] = _hits.get(key, 0) + 1
    if _hits[key] > settings.auth_rate_limit_per_minute:
        raise RateLimitedError("Too many requests, try again in a minute", "RATE_LIMITED")
