"""Trace context propagation for the AI plane: read or mint X-Trace-Id, tag log records, echo the header."""

from __future__ import annotations

import logging
import re
import uuid
from collections.abc import Awaitable, Callable
from contextvars import ContextVar
from typing import Any

from fastapi import FastAPI

TRACE_ID_HEADER = "X-Trace-Id"
_HEADER_KEY = TRACE_ID_HEADER.lower().encode("ascii")
_TRACE_ID_PATTERN = re.compile(r"^[A-Za-z0-9._-]{1,128}$")
_LOG_FORMAT = "%(asctime)s %(levelname)s %(name)s traceId=%(traceId)s %(message)s"

_current_trace_id: ContextVar[str | None] = ContextVar("trace_id", default=None)
_installed = False

Scope = dict[str, Any]
Message = dict[str, Any]
Receive = Callable[[], Awaitable[Message]]
Send = Callable[[Message], Awaitable[None]]
AsgiApp = Callable[[Scope, Receive, Send], Awaitable[None]]


def current_trace_id() -> str | None:
    return _current_trace_id.get()


class TraceContextMiddleware:
    def __init__(self, app: AsgiApp) -> None:
        self._app = app

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self._app(scope, receive, send)
            return
        trace_id = _request_trace_id(scope)
        token = _current_trace_id.set(trace_id)

        async def send_with_trace(message: Message) -> None:
            if message["type"] == "http.response.start":
                headers = message.setdefault("headers", [])
                headers.append((_HEADER_KEY, trace_id.encode("ascii")))
            await send(message)

        try:
            await self._app(scope, receive, send_with_trace)
        finally:
            _current_trace_id.reset(token)


def install_trace_context(app: FastAPI) -> None:
    _install_record_factory()
    app.add_middleware(TraceContextMiddleware)


def _install_record_factory() -> None:
    global _installed
    if _installed:
        return
    previous = logging.getLogRecordFactory()

    def factory(*args: Any, **kwargs: Any) -> logging.LogRecord:
        record = previous(*args, **kwargs)
        record.traceId = current_trace_id() or "-"
        return record

    logging.setLogRecordFactory(factory)
    for handler in logging.getLogger().handlers:
        handler.setFormatter(logging.Formatter(_LOG_FORMAT))
    _installed = True


def _request_trace_id(scope: Scope) -> str:
    for key, value in scope.get("headers", ()):
        if key.lower() == _HEADER_KEY:
            candidate = value.decode("ascii", errors="replace")
            if _TRACE_ID_PATTERN.match(candidate):
                return candidate
            break
    return uuid.uuid4().hex
