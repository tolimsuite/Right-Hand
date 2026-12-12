"""Asynchronous video generation gateway for OpenAI-compatible task APIs."""

from __future__ import annotations

import asyncio
import time
from dataclasses import dataclass
from typing import TYPE_CHECKING
from urllib.parse import quote

import httpx

if TYPE_CHECKING:
    from config.settings import Settings

_TASK_ID_PLACEHOLDER = "{taskId}"
_DEFAULT_SUCCESS_STATUSES = frozenset({"succeeded", "success", "completed", "done", "finished"})
_DEFAULT_FAILURE_STATUSES = frozenset({"failed", "error", "cancelled", "canceled", "expired"})


@dataclass(frozen=True, slots=True)
class VideoResult:
    status: str
    url: str


async def submit_video(prompt: str, seconds: int, settings: Settings) -> str:
    base_url, api_key = _require_configuration(settings)
    _require_path(settings.video_submit_path)
    _require_pointer(settings.video_task_id_ptr)
    payload = {"model": settings.video_model, "prompt": prompt, "seconds": seconds}
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        response = await client.post(
            f"{base_url}{settings.video_submit_path}",
            headers={"Authorization": f"Bearer {api_key}"},
            json=payload,
        )
        response.raise_for_status()
        body = _json_body(response)
    task_id = _pointer(body, settings.video_task_id_ptr)
    if not isinstance(task_id, str) or not task_id:
        raise RuntimeError("video_task_missing_id")
    return task_id


async def poll_video(
    task_id: str,
    settings: Settings,
    interval: float | None = None,
    timeout: float | None = None,
) -> VideoResult:
    base_url, api_key = _require_configuration(settings)
    _require_pointer(settings.video_status_ptr)
    _require_pointer(settings.video_result_ptr)
    poll_path = _poll_path(settings.video_poll_path, task_id)
    wait_seconds = settings.video_poll_interval_seconds if interval is None else interval
    if wait_seconds < 0:
        raise ValueError(f"invalid_poll_interval: {wait_seconds}")
    limit = settings.video_poll_timeout_seconds if timeout is None else timeout
    if limit < 0:
        raise ValueError(f"invalid_poll_timeout: {limit}")
    success = _statuses(settings.video_success_statuses, _DEFAULT_SUCCESS_STATUSES)
    failure = _statuses(settings.video_failure_statuses, _DEFAULT_FAILURE_STATUSES)
    deadline = time.monotonic() + limit
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        while True:
            response = await client.get(
                f"{base_url}{poll_path}",
                headers={"Authorization": f"Bearer {api_key}"},
            )
            response.raise_for_status()
            body = _json_body(response)
            raw_status = _pointer(body, settings.video_status_ptr)
            status = raw_status.strip().lower() if isinstance(raw_status, str) else ""
            if status in success:
                result_url = _pointer(body, settings.video_result_ptr)
                if not isinstance(result_url, str) or not result_url:
                    raise RuntimeError("video_task_missing_result")
                return VideoResult(status=status, url=result_url)
            if status in failure:
                raise RuntimeError("video_task_failed")
            if time.monotonic() >= deadline:
                raise TimeoutError("video_task_timeout")
            if wait_seconds > 0:
                await asyncio.sleep(wait_seconds)


def _json_body(response: httpx.Response) -> object:
    try:
        return response.json()
    except ValueError as error:
        raise RuntimeError("invalid_video_response") from error


def _require_configuration(settings: Settings) -> tuple[str, str]:
    if settings.inference_base_url is None or settings.inference_api_key is None:
        raise RuntimeError("inference_not_configured")
    return settings.inference_base_url.rstrip("/"), settings.inference_api_key


def _require_path(path: str) -> None:
    if not path.startswith("/"):
        raise RuntimeError("video_config_invalid")


def _require_pointer(pointer: str) -> None:
    if not pointer.startswith("/"):
        raise RuntimeError("video_config_invalid")


def _poll_path(template: str, task_id: str) -> str:
    _require_path(template)
    if _TASK_ID_PLACEHOLDER not in template:
        raise RuntimeError("video_config_invalid")
    return template.replace(_TASK_ID_PLACEHOLDER, quote(task_id, safe=""))


def _statuses(raw: str, fallback: frozenset[str]) -> frozenset[str]:
    values = frozenset(part.strip().lower() for part in raw.split(",") if part.strip())
    return values or fallback


def _pointer(document: object, pointer: str) -> object | None:
    current = document
    for raw_token in pointer.split("/")[1:]:
        token = raw_token.replace("~1", "/").replace("~0", "~")
        if isinstance(current, dict):
            current = current.get(token)
        elif isinstance(current, list):
            try:
                index = int(token)
            except ValueError:
                return None
            if index < 0 or index >= len(current):
                return None
            current = current[index]
        else:
            return None
    return current
