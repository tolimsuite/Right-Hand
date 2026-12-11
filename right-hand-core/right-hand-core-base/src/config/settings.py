"""Environment-backed settings for the Right-Hand AI plane."""

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="RIGHT_HAND_", frozen=True)

    app_name: str = "right-hand-core"
    inference_base_url: str | None = None
    inference_api_key: str | None = None
    inference_model: str = "gpt-4o-mini"
    request_timeout_seconds: float = 60.0
