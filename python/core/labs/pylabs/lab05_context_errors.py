"""Lab 05 - Context managers and exceptions (docs Level 5, topics 43-52)."""
from __future__ import annotations

import contextlib
import os
import time
from dataclasses import dataclass
from typing import Callable, Iterator


class Timer:
    """Class-based context manager. __exit__ returning a falsy value lets exceptions propagate."""

    def __init__(self, clock: Callable[[], float] = time.perf_counter) -> None:
        self.clock = clock
        self.elapsed: float | None = None

    def __enter__(self) -> Timer:
        self._start = self.clock()
        return self

    def __exit__(self, exc_type, exc, tb) -> bool:
        self.elapsed = self.clock() - self._start
        return False


@contextlib.contextmanager
def temp_env(**overrides: str | None) -> Iterator[None]:
    """Set (or unset, with None) env vars, restoring the originals even if the block raises."""
    saved = {k: os.environ.get(k) for k in overrides}
    try:
        for k, v in overrides.items():
            if v is None:
                os.environ.pop(k, None)
            else:
                os.environ[k] = v
        yield
    finally:   # without try/finally an exception in the with-block would skip the restore
        for k, v in saved.items():
            if v is None:
                os.environ.pop(k, None)
            else:
                os.environ[k] = v


class Transaction:
    """Commit on success, roll back on error, never swallow the error."""

    def __init__(self) -> None:
        self.log: list[str] = []

    def __enter__(self) -> Transaction:
        self.log.append("begin")
        return self

    def __exit__(self, exc_type, exc, tb) -> None:
        self.log.append("rollback" if exc_type else "commit")


def open_all(paths: list[str], opener: Callable = open) -> list[str]:
    """ExitStack: a dynamic number of resources, all closed even if a later open fails."""
    with contextlib.ExitStack() as stack:
        files = [stack.enter_context(opener(p)) for p in paths]
        return [f.read() for f in files]


# --- exceptions ------------------------------------------------------------
class AppError(Exception):
    """Root of the application's hierarchy: callers can catch everything of ours in one clause."""


class NotFound(AppError):
    def __init__(self, kind: str, key: object) -> None:
        super().__init__(f"{kind} {key!r} not found")
        self.kind, self.key = kind, key


class ValidationError(AppError):
    def __init__(self, field: str, message: str) -> None:
        super().__init__(f"{field}: {message}")
        self.field = field


class ConfigError(AppError):
    pass


def load_port(raw: str) -> int:
    """Translate a low-level error into a domain error, keeping the cause (`raise ... from`)."""
    try:
        port = int(raw)
    except ValueError as e:
        raise ConfigError(f"invalid port {raw!r}") from e
    if not 0 < port < 65536:
        raise ConfigError(f"port out of range: {port}")
    return port


@dataclass
class SignUp:
    email: str
    age: int
    password: str


def validate(form: SignUp) -> None:
    """Report *all* problems at once with an ExceptionGroup instead of stopping at the first."""
    errors: list[Exception] = []
    if "@" not in form.email:
        errors.append(ValidationError("email", "missing @"))
    if form.age < 18:
        errors.append(ValidationError("age", "must be 18+"))
    if len(form.password) < 8:
        err = ValidationError("password", "too short")
        err.add_note("hint: use at least 8 characters")   # 3.11+: extra context shown in tracebacks
        errors.append(err)
    if errors:
        raise ExceptionGroup("invalid sign-up", errors)


def field_errors(form: SignUp) -> dict[str, str]:
    errors: dict[str, str] = {}
    try:
        validate(form)
    except* ValidationError as group:   # matches inside the group; return/break/continue are illegal here
        errors = {e.field: str(e) for e in group.exceptions}
    return errors


def find_user(users: dict[int, str], user_id: int) -> str:
    try:
        return users[user_id]
    except KeyError:
        raise NotFound("user", user_id) from None   # hide the irrelevant KeyError context


def safe_divide(a: float, b: float) -> tuple[float | None, list[str]]:
    """try / except / else / finally: else runs only on success, finally always."""
    trail: list[str] = []
    result = None
    try:
        q = a / b
    except ZeroDivisionError:
        trail.append("except")
    else:
        trail.append("else")
        result = q
    finally:
        trail.append("finally")
    return result, trail


def first_existing(paths: list[str]) -> str | None:
    for p in paths:
        with contextlib.suppress(FileNotFoundError):
            with open(p) as f:
                return f.read()
    return None
