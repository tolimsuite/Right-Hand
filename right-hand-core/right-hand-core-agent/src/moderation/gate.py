"""Content moderation gate: local blocked terms plus an optional provider check."""

from __future__ import annotations

import json
import logging
from typing import TYPE_CHECKING

import httpx

if TYPE_CHECKING:
    from config.settings import Settings

_logger = logging.getLogger(__name__)

MAX_RESPONSE_BYTES = 256 * 1024

CONTENT_BLOCKED_CODE = "AGENT_CONTENT_BLOCKED"
MODERATION_UNAVAILABLE_CODE = "AGENT_MODERATION_UNAVAILABLE"

_CONTENT_BLOCKED_MESSAGE = "agent content blocked"
_MODERATION_UNAVAILABLE_MESSAGE = "agent moderation unavailable"


class AgentRejected(Exception):

    def __init__(self, code: str, message: str) -> None:
        super().__init__(message)
        self.code = code
        self.message = message


async def check_request(prompt: str, settings: Settings) -> None:
    if _hits_blocked_term(prompt, settings.moderation_blocked_terms):
        raise AgentRejected(CONTENT_BLOCKED_CODE, _CONTENT_BLOCKED_MESSAGE)
    base_url = settings.moderation_base_url
    if base_url is None:
        return
    flagged, categories = await _provider_verdict(prompt, base_url, settings)
    if flagged:
        _logger.info("moderation flagged categories=%s", ",".join(categories))
        raise AgentRejected(CONTENT_BLOCKED_CODE, _CONTENT_BLOCKED_MESSAGE)


def _hits_blocked_term(prompt: str, blocked_terms: str) -> bool:
    haystack = prompt.casefold()
    return any(
        term.strip().casefold() in haystack
        for term in blocked_terms.split(",")
        if term.strip()
    )


async def _provider_verdict(
    prompt: str, base_url: str, settings: Settings
) -> tuple[bool, tuple[str, ...]]:
    try:
        body = await _fetch_moderation(prompt, base_url, settings)
        return _flagged_categories(body)
    except (httpx.HTTPError, ValueError) as exception:
        # Only the error type is logged: provider messages and bodies can echo the prompt.
        _logger.warning(
            "moderation unavailable code=%s error=%s",
            MODERATION_UNAVAILABLE_CODE,
            type(exception).__name__,
        )
        raise AgentRejected(
            MODERATION_UNAVAILABLE_CODE, _MODERATION_UNAVAILABLE_MESSAGE
        ) from exception


async def _fetch_moderation(prompt: str, base_url: str, settings: Settings) -> object:
    url = f"{base_url.rstrip('/')}/moderations"
    headers: dict[str, str] = {}
    if settings.moderation_api_key is not None:
        headers["Authorization"] = f"Bearer {settings.moderation_api_key}"
    async with httpx.AsyncClient(timeout=settings.moderation_timeout_seconds) as client:
        async with client.stream(
            "POST",
            url,
            headers=headers,
            json={"model": settings.moderation_model, "input": prompt},
        ) as response:
            response.raise_for_status()
            raw = await _read_bounded(response)
    return json.loads(raw)


async def _read_bounded(response: httpx.Response) -> bytes:
    chunks: list[bytes] = []
    size = 0
    async for chunk in response.aiter_bytes():
        size += len(chunk)
        if size > MAX_RESPONSE_BYTES:
            raise ValueError("moderation_response_too_large")
        chunks.append(chunk)
    return b"".join(chunks)


def _flagged_categories(body: object) -> tuple[bool, tuple[str, ...]]:
    results = body.get("results") if isinstance(body, dict) else None
    if not isinstance(results, list) or not results:
        raise ValueError("moderation_invalid_response")
    flagged = False
    categories: set[str] = set()
    for result in results:
        if not isinstance(result, dict):
            raise ValueError("moderation_invalid_response")
        verdict = result.get("flagged")
        labels = result.get("categories")
        if not isinstance(verdict, bool) or not isinstance(labels, dict):
            raise ValueError("moderation_invalid_response")
        for label, hit in labels.items():
            if not isinstance(label, str) or not isinstance(hit, bool):
                raise ValueError("moderation_invalid_response")
            if hit:
                categories.add(label)
        flagged = flagged or verdict
    return flagged, tuple(sorted(categories))
