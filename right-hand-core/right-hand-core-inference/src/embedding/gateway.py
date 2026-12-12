"""Embedding gateway for OpenAI-compatible embedding APIs."""

from __future__ import annotations

from typing import TYPE_CHECKING

import httpx

if TYPE_CHECKING:
    from config.settings import Settings


async def embed(texts: list[str], model: str, settings: Settings) -> list[list[float]]:
    if not texts:
        return []
    if settings.embedding_base_url is None or settings.embedding_api_key is None:
        raise RuntimeError("inference_not_configured")
    url = f"{settings.embedding_base_url.rstrip('/')}/embeddings"
    payload = {"model": model, "input": texts, "encoding_format": "float"}
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        response = await client.post(
            url,
            headers={"Authorization": f"Bearer {settings.embedding_api_key}"},
            json=payload,
        )
        response.raise_for_status()
        body = _json_body(response)
    return _parse_embeddings(body, len(texts))


def _json_body(response: httpx.Response) -> object:
    try:
        return response.json()
    except ValueError as error:
        raise RuntimeError("invalid_embedding_response") from error


def _parse_embeddings(body: object, expected: int) -> list[list[float]]:
    data = body.get("data") if isinstance(body, dict) else None
    if not isinstance(data, list) or len(data) != expected:
        raise RuntimeError("invalid_embedding_response")
    slots: list[list[float] | None] = [None] * expected
    for position, item in enumerate(data):
        if not isinstance(item, dict):
            raise RuntimeError("invalid_embedding_response")
        index = item.get("index", position)
        if not isinstance(index, int) or index < 0 or index >= expected or slots[index] is not None:
            raise RuntimeError("invalid_embedding_response")
        vector = item.get("embedding")
        if not isinstance(vector, list) or not vector:
            raise RuntimeError("invalid_embedding_response")
        if not all(isinstance(value, int | float) and not isinstance(value, bool) for value in vector):
            raise RuntimeError("invalid_embedding_response")
        slots[index] = [float(value) for value in vector]
    if any(slot is None for slot in slots):
        raise RuntimeError("invalid_embedding_response")
    return [slot for slot in slots if slot is not None]
