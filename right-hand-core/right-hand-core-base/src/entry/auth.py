"""Internal credential enforcement for the AI plane's business routes."""

from __future__ import annotations

import hmac
import logging
from collections.abc import Awaitable, Callable
from typing import Any

from fastapi import FastAPI
from fastapi.responses import JSONResponse

from config.settings import Settings

_logger = logging.getLogger(__name__)

INTERNAL_TOKEN_HEADER = "X-Right-Hand-Token"
EXEMPT_PATHS = frozenset({"/health", "/docs", "/openapi.json"})
_HEADER_NAME = INTERNAL_TOKEN_HEADER.lower().encode("ascii")

Scope = dict[str, Any]
Message = dict[str, Any]
Receive = Callable[[], Awaitable[Message]]
Send = Callable[[Message], Awaitable[None]]
AsgiApp = Callable[[Scope, Receive, Send], Awaitable[None]]


class InternalTokenMiddleware:
    def __init__(self, app: AsgiApp, token: str) -> None:
        self._app = app
        self._token = token

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http" or scope.get("path") in EXEMPT_PATHS:
            await self._app(scope, receive, send)
            return
        if not hmac.compare_digest(_header_value(scope), self._token.encode("utf-8")):
            response = JSONResponse(
                status_code=401,
                content={"code": "UNAUTHENTICATED", "message": "internal token required"},
            )
            await response(scope, receive, send)
            return
        await self._app(scope, receive, send)


def install_internal_auth(app: FastAPI, settings: Settings) -> None:
    token = (settings.internal_token or "").strip()
    if not token:
        _logger.warning(
            "internal token is not configured; business routes accept unauthenticated calls"
        )
        return
    app.add_middleware(InternalTokenMiddleware, token=token)


def _header_value(scope: Scope) -> bytes:
    for key, value in scope.get("headers", ()):
        if key.lower() == _HEADER_NAME:
            return value
    return b""
