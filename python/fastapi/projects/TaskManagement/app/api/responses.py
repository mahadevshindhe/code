from typing import Any

from app.schemas.common import ErrorResponse


def errors(*status_codes: int) -> dict[int | str, dict[str, Any]]:
    """OpenAPI `responses` entries for the standard error body."""
    return {code: {"model": ErrorResponse} for code in status_codes}
