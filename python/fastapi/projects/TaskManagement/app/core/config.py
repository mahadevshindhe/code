from pathlib import Path

from pydantic import Field, SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    secret_key: SecretStr = Field(min_length=32)
    database_url: str

    access_token_expire_minutes: int = 15
    refresh_token_expire_days: int = 7
    auth_rate_limit_per_minute: int = 10

    cors_origins: list[str] = []
    upload_dir: Path = Path("uploads")
    log_level: str = "INFO"

    smtp_host: str = ""
    smtp_port: int = 587
    smtp_user: str = ""
    smtp_password: SecretStr = SecretStr("")
    smtp_starttls: bool = True
    mail_from: str = "noreply@taskapp.example.com"


settings = Settings()  # type: ignore[call-arg]  # required values come from the environment
