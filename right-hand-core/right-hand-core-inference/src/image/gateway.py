"""Image generation gateway for OpenAI-compatible image APIs."""

from __future__ import annotations

from dataclasses import dataclass
from typing import TYPE_CHECKING

import httpx

if TYPE_CHECKING:
    from config.settings import Settings

_DEFAULT_MIME = "image/png"


@dataclass(frozen=True, slots=True)
class GeneratedImage:
    url_or_b64: str
    mime: str
    is_base64: bool = False


async def generate_image(
    prompt: str,
    size: str = "1024x1024",
    n: int = 1,
    *,
    settings: Settings,
) -> list[GeneratedImage]:
    if n < 1:
        raise ValueError("invalid_image_request")
    if settings.image_base_url is None or settings.image_api_key is None:
        raise RuntimeError("inference_not_configured")
    url = f"{settings.image_base_url.rstrip('/')}/images/generations"
    payload = {
        "model": settings.image_model,
        "prompt": prompt,
        "size": size,
        "n": n,
        "response_format": "b64_json",
    }
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        response = await client.post(
            url,
            headers={"Authorization": f"Bearer {settings.image_api_key}"},
            json=payload,
        )
        response.raise_for_status()
        body = _json_body(response)
    return _parse_images(body)


def _json_body(response: httpx.Response) -> object:
    try:
        return response.json()
    except ValueError as error:
        raise RuntimeError("invalid_image_response") from error


def _parse_images(body: object) -> list[GeneratedImage]:
    data = body.get("data") if isinstance(body, dict) else None
    if not isinstance(data, list) or not data:
        raise RuntimeError("invalid_image_response")
    images: list[GeneratedImage] = []
    for item in data:
        if not isinstance(item, dict):
            raise RuntimeError("invalid_image_response")
        encoded = item.get("b64_json")
        if isinstance(encoded, str) and encoded:
            images.append(GeneratedImage(encoded, _mime_of(item), is_base64=True))
            continue
        remote = item.get("url")
        if isinstance(remote, str) and remote:
            images.append(GeneratedImage(remote, _mime_of(item)))
            continue
        raise RuntimeError("invalid_image_response")
    return images


def _mime_of(item: dict[str, object]) -> str:
    mime = item.get("mime_type")
    return mime if isinstance(mime, str) and mime else _DEFAULT_MIME
