"""Environment-backed settings for the Right-Hand AI plane."""

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="RIGHT_HAND_", frozen=True)

    app_name: str = "right-hand-core"
    inference_base_url: str | None = None
    inference_api_key: str | None = None
    inference_model: str = "gpt-4o-mini"
    request_timeout_seconds: float = 60.0

    image_base_url: str | None = None
    image_api_key: str | None = None
    image_model: str = "gpt-image-1"

    embedding_base_url: str | None = None
    embedding_api_key: str | None = None
    embedding_model: str = "text-embedding-3-small"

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
