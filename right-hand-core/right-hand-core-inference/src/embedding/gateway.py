"""Embedding gateway placeholder."""

from __future__ import annotations


async def embed(texts: list[str], model: str) -> list[list[float]]:
    raise NotImplementedError("embedding provider adapter not configured")
