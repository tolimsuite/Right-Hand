"""Chat completion gateway for OpenAI-compatible inference APIs."""

from __future__ import annotations

from typing import TYPE_CHECKING

import httpx

if TYPE_CHECKING:
    from config.settings import Settings


async def complete(prompt: str, settings: Settings) -> tuple[str, int, int]:
    if settings.inference_base_url is None or settings.inference_api_key is None:
        raise RuntimeError("inference_not_configured")
    url = f"{settings.inference_base_url.rstrip('/')}/chat/completions"
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        response = await client.post(
            url,
            headers={"Authorization": f"Bearer {settings.inference_api_key}"},
            json={"model": settings.inference_model, "messages": [{"role": "user", "content": prompt}]},
        )
        response.raise_for_status()
        body = response.json()
    text = body["choices"][0]["message"]["content"]
    usage = body.get("usage") or {}
    return text, int(usage.get("prompt_tokens", 0)), int(usage.get("completion_tokens", 0))
