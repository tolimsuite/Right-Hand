"""Sync embedding callable over the async inference gateway, plus the recall error code."""

from __future__ import annotations

import asyncio
from collections.abc import Awaitable, Callable
from typing import TYPE_CHECKING

if TYPE_CHECKING:
    from config.settings import Settings

RECALL_UNAVAILABLE_CODE = "20001"

Embedder = Callable[[list[str]], list[list[float]]]


class MemoryRecallError(RuntimeError):
    code = RECALL_UNAVAILABLE_CODE

    def __init__(self, message: str, *, code: str = RECALL_UNAVAILABLE_CODE) -> None:
        super().__init__(message)
        self.code = code


def build_embedder(
    settings: Settings,
    *,
    embed: Callable[[list[str], str, "Settings"], Awaitable[list[list[float]]]] | None = None,
    runner: Callable[[Awaitable[list[list[float]]]], list[list[float]]] | None = None,
    model: str | None = None,
) -> Embedder:
    if embed is None:
        # Kept lazy so the memory member stays importable without the inference member on the path.
        from embedding.gateway import embed as gateway_embed

        embed = gateway_embed
    execute = asyncio.run if runner is None else runner
    embedding_model = settings.embedding_model if model is None else model

    def embed_texts(texts: list[str]) -> list[list[float]]:
        if not texts:
            return []
        try:
            vectors = execute(embed(texts, embedding_model, settings))
        except MemoryRecallError:
            raise
        except Exception as error:
            # HTTP client failures (httpx transport/status errors) are not RuntimeErrors; they must
            # still surface as the recall error code instead of a generic 500.
            raise MemoryRecallError(f"embedding unavailable: {error}") from error
        if len(vectors) != len(texts):
            raise MemoryRecallError(f"embedding count mismatch: expected {len(texts)}, got {len(vectors)}")
        return vectors

    return embed_texts
