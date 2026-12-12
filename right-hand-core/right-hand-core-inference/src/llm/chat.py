"""Chat completion gateway for OpenAI-compatible inference APIs."""

from __future__ import annotations

import json
from collections.abc import Awaitable, Callable
from typing import TYPE_CHECKING

import httpx

if TYPE_CHECKING:
    from config.settings import Settings


class InferenceNotConfigured(RuntimeError):

    def __init__(self) -> None:
        super().__init__("inference_not_configured")


def _endpoint(settings: Settings) -> str:
    if settings.inference_base_url is None or settings.inference_api_key is None:
        raise InferenceNotConfigured()
    return f"{settings.inference_base_url.rstrip('/')}/chat/completions"


def _headers(settings: Settings) -> dict[str, str]:
    return {"Authorization": f"Bearer {settings.inference_api_key}"}


async def complete(prompt: str, settings: Settings) -> tuple[str, int, int]:
    url = _endpoint(settings)
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        response = await client.post(
            url,
            headers=_headers(settings),
            json={"model": settings.inference_model, "messages": [{"role": "user", "content": prompt}]},
        )
        response.raise_for_status()
        body = response.json()
    text = body["choices"][0]["message"]["content"]
    usage = body.get("usage") or {}
    return text, int(usage.get("prompt_tokens", 0)), int(usage.get("completion_tokens", 0))


async def stream_complete(
    prompt: str,
    settings: Settings,
    on_delta: Callable[[str], Awaitable[None]],
) -> tuple[str, int, int]:
    url = _endpoint(settings)
    parts: list[str] = []
    prompt_tokens = 0
    completion_tokens = 0
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        async with client.stream(
            "POST",
            url,
            headers=_headers(settings),
            json={
                "model": settings.inference_model,
                "messages": [{"role": "user", "content": prompt}],
                "stream": True,
            },
        ) as response:
            response.raise_for_status()
            async for line in response.aiter_lines():
                if not line.startswith("data:"):
                    continue
                data = line.removeprefix("data:").strip()
                if data == "[DONE]":
                    break
                chunk = json.loads(data)
                usage = chunk.get("usage")
                if usage:
                    prompt_tokens = int(usage.get("prompt_tokens", prompt_tokens))
                    completion_tokens = int(usage.get("completion_tokens", completion_tokens))
                choices = chunk.get("choices") or []
                if not choices:
                    continue
                delta = (choices[0].get("delta") or {}).get("content")
                if delta:
                    parts.append(delta)
                    await on_delta(delta)
    return "".join(parts), prompt_tokens, completion_tokens
