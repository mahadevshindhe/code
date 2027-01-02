"""Typed configuration from environment variables or a .env file.

https://fastapi.tiangolo.com/advanced/settings/
https://fastapi.tiangolo.com/how-to/conditional-openapi/
"""
from functools import lru_cache
from typing import Annotated

import pytest
from fastapi import Depends, FastAPI
from fastapi.testclient import TestClient
from pydantic import SecretStr, ValidationError
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    # extra="ignore": .env may hold variables meant for other lessons.
    model_config = SettingsConfigDict(env_file=".env", env_prefix="SHOP_", extra="ignore")

    name: str = "My shop"
    page_size: int = 20
    api_key: SecretStr = SecretStr("")  # shown as ********** if printed or logged


@lru_cache  # read once, not on every request
def get_settings() -> Settings:
    return Settings()


app = FastAPI()


@app.get("/info")
async def info(settings: Annotated[Settings, Depends(get_settings)]):
    return {"name": settings.name, "page_size": settings.page_size}


def test_env_is_read_and_checked(monkeypatch):
    monkeypatch.setenv("SHOP_PAGE_SIZE", "5")
    monkeypatch.setenv("SHOP_API_KEY", "hidden-value")
    settings = Settings(_env_file=None)
    assert settings.page_size == 5
    assert "hidden-value" not in repr(settings)
    monkeypatch.setenv("SHOP_PAGE_SIZE", "many")
    with pytest.raises(ValidationError):
        Settings(_env_file=None)


def test_override_in_tests():
    app.dependency_overrides[get_settings] = lambda: Settings(_env_file=None, name="Test", page_size=1)
    try:
        assert TestClient(app).get("/info").json() == {"name": "Test", "page_size": 1}
    finally:
        app.dependency_overrides.clear()
