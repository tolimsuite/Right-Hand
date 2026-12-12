"""Environment-backed settings for the Right-Hand AI plane."""

from urllib.parse import urlsplit

from pydantic import Field, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="RIGHT_HAND_", frozen=True)

    app_name: str = "right-hand-core"
    inference_base_url: str | None = None
    inference_api_key: str | None = None
    inference_model: str = "gpt-4o-mini"
    request_timeout_seconds: float = 60.0
    request_base_url: str | None = None
    internal_token: str | None = None

    tool_allowlist: str = ""
    tool_timeout_seconds: float = Field(default=20.0, gt=0)
    tool_max_attempts: int = Field(default=2, ge=1, le=5)
    tool_approval_required: str = ""
    tool_approval_dir: str = "./data/tool-approvals"

    subagent_enabled: bool = False
    team_dispatch_enabled: bool = False

    automation_scheduler_enabled: bool = True
    automation_scheduler_tick_seconds: float = Field(default=30.0, gt=0)

    browser_cdp_url: str | None = None
    browser_timeout_seconds: float = 10.0
    browser_max_response_bytes: int = 2 * 1024 * 1024

    image_base_url: str | None = None
    image_api_key: str | None = None
    image_model: str = "gpt-image-1"

    embedding_base_url: str | None = None
    embedding_api_key: str | None = None
    embedding_model: str = "text-embedding-3-small"

    moderation_base_url: str | None = None
    moderation_api_key: str | None = None
    moderation_model: str = "omni-moderation-latest"
    moderation_blocked_terms: str = ""
    moderation_timeout_seconds: float = 5.0

    video_model: str = "sora-2"
    video_submit_path: str = "/tasks/video"
    video_poll_path: str = "/tasks/video/{taskId}"
    video_task_id_ptr: str = "/id"
    video_status_ptr: str = "/status"
    video_result_ptr: str = "/output/url"
    video_success_statuses: str = "succeeded,success,completed,done,finished"
    video_failure_statuses: str = "failed,error,cancelled,canceled,expired"
    video_poll_interval_seconds: float = 2.0
    video_poll_timeout_seconds: float = 300.0

    models: str | None = None

    memory_dir: str = "./data/memory"
    memory_maintenance_enabled: bool = True
    memory_maintenance_tick_seconds: float = 60.0

    checkpoint_dir: str = "./data/checkpoints"
    session_dir: str = "./data/sessions"
    automation_dir: str = "./data/automations"
    run_receipt_dir: str = "./data/run-receipts"
    run_receipt_max_entries: int = Field(default=500, ge=1)
    run_receipt_ttl_seconds: float = Field(default=86400.0, gt=0)

    langfuse_host: str | None = None
    langfuse_public_key: str | None = None
    langfuse_secret_key: str | None = None

    @field_validator("browser_cdp_url")
    @classmethod
    def _validate_browser_cdp_url(cls, value: str | None) -> str | None:
        if value is None:
            return None
        cleaned = value.strip()
        parts = urlsplit(cleaned)
        if parts.scheme.lower() not in ("ws", "wss") or not parts.netloc:
            raise ValueError("browser_cdp_url must be a ws:// or wss:// endpoint")
        return cleaned
