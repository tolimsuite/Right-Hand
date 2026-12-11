"""Chrome DevTools Protocol browser session with bounded, validated actions."""

from __future__ import annotations

import asyncio
import json
import logging
from collections.abc import AsyncIterator, Awaitable, Callable
from contextlib import asynccontextmanager
from functools import partial
from typing import Any, Protocol
from urllib.parse import urlsplit

import websockets
from websockets.exceptions import WebSocketException

from .errors import BrowserActionFailed, BrowserInvalidInput, BrowserUnavailable

_logger = logging.getLogger(__name__)

DEFAULT_TIMEOUT_SECONDS = 10.0
DEFAULT_MAX_RESPONSE_BYTES = 2 * 1024 * 1024

_HTTP_SCHEMES = ("http", "https")
_MAX_URL_CHARS = 4096
_MAX_EXPRESSION_CHARS = 32 * 1024
_MAX_SELECTOR_CHARS = 512
_MAX_TEXT_CHARS = 4096
_LOAD_EVENT_WAIT_SECONDS = 5.0
_FRAME_HEADROOM_BYTES = 64 * 1024

_PAGE_IDENTITY_EXPRESSION = "({url: document.location.href, title: document.title})"

_CLICK_EXPRESSION = (
    "(function () {"
    " var element = document.querySelector(%s);"
    " if (!element) { return false; }"
    " element.scrollIntoView({block: 'center', inline: 'center'});"
    " element.click();"
    " return true;"
    "})()"
)

_TYPE_EXPRESSION = (
    "(function () {"
    " var element = document.querySelector(%s);"
    " if (!element) { return false; }"
    " element.focus();"
    " element.value = %s;"
    " element.dispatchEvent(new Event('input', {bubbles: true}));"
    " element.dispatchEvent(new Event('change', {bubbles: true}));"
    " return true;"
    "})()"
)


class CdpConnection(Protocol):
    async def send(self, message: str) -> None: ...

    async def recv(self) -> str | bytes: ...

    async def close(self) -> None: ...


Connector = Callable[[str], Awaitable[CdpConnection]]


async def _open(endpoint: str, *, max_size: int, open_timeout: float) -> CdpConnection:
    return await websockets.connect(endpoint, max_size=max_size, open_timeout=open_timeout)


class BrowserSession:
    def __init__(
        self,
        endpoint: str,
        *,
        timeout_seconds: float = DEFAULT_TIMEOUT_SECONDS,
        max_response_bytes: int = DEFAULT_MAX_RESPONSE_BYTES,
        connect: Connector | None = None,
    ) -> None:
        if not isinstance(endpoint, str) or not endpoint.strip():
            raise ValueError("browser_endpoint_required")
        if isinstance(timeout_seconds, bool) or timeout_seconds <= 0:
            raise ValueError("browser_timeout_seconds_must_be_positive")
        if isinstance(max_response_bytes, bool) or max_response_bytes <= 0:
            raise ValueError("browser_max_response_bytes_must_be_positive")
        self._endpoint = endpoint.strip()
        self._timeout = float(timeout_seconds)
        self._max_response_bytes = max_response_bytes
        self._connect = connect or partial(
            _open,
            max_size=max_response_bytes + _FRAME_HEADROOM_BYTES,
            open_timeout=self._timeout,
        )
        self._lock = asyncio.Lock()
        self._next_id = 0

    async def navigate(self, url: str) -> dict[str, Any]:
        target = _validated_url(url)
        async with self._lock:
            async with self._connection() as connection:
                events: list[dict[str, Any]] = []
                await self._command(connection, "Page.enable", events=events)
                outcome = await self._command(
                    connection, "Page.navigate", {"url": target}, events=events
                )
                error_text = outcome.get("errorText")
                if isinstance(error_text, str) and error_text:
                    raise BrowserActionFailed(f"browser_navigate_failed: {error_text}")
                await self._await_load_event(connection, events)
                current_url, title = await self._page_identity(connection)
        return {"url": current_url or target, "title": title}

    async def evaluate(self, expression: str) -> dict[str, Any]:
        script = _validated_expression(expression)
        async with self._lock:
            async with self._connection() as connection:
                value = await self._evaluate_value(connection, script)
        result = {"result": value}
        _require_within_cap(result, self._max_response_bytes, "browser_evaluate")
        return result

    async def click(self, selector: str) -> dict[str, Any]:
        target = _validated_selector(selector, "browser_click")
        expression = _CLICK_EXPRESSION % json.dumps(target)
        async with self._lock:
            async with self._connection() as connection:
                clicked = await self._evaluate_boolean(connection, expression, "browser_click")
        return {"clicked": clicked}

    async def type_text(self, selector: str, text: str) -> dict[str, Any]:
        target = _validated_selector(selector, "browser_type")
        content = _validated_text(text)
        expression = _TYPE_EXPRESSION % (json.dumps(target), json.dumps(content))
        async with self._lock:
            async with self._connection() as connection:
                typed = await self._evaluate_boolean(connection, expression, "browser_type")
        return {"typed": typed}

    async def screenshot(self) -> dict[str, Any]:
        async with self._lock:
            async with self._connection() as connection:
                outcome = await self._command(
                    connection, "Page.captureScreenshot", {"format": "png"}
                )
        data = outcome.get("data")
        if not isinstance(data, str) or not data:
            raise BrowserActionFailed("browser_invalid_screenshot")
        if len(data.encode("utf-8")) > self._max_response_bytes:
            raise BrowserActionFailed("browser_response_too_large: browser_screenshot")
        return {"format": "png", "data": data}

    @asynccontextmanager
    async def _connection(self) -> AsyncIterator[CdpConnection]:
        try:
            connection = await self._connect(self._endpoint)
        except (OSError, WebSocketException, TimeoutError) as exc:
            raise BrowserUnavailable("browser_unreachable") from exc
        try:
            yield connection
        finally:
            await _close(connection)

    async def _command(
        self,
        connection: CdpConnection,
        method: str,
        params: dict[str, Any] | None = None,
        *,
        events: list[dict[str, Any]] | None = None,
    ) -> dict[str, Any]:
        self._next_id += 1
        message_id = self._next_id
        payload = json.dumps({"id": message_id, "method": method, "params": params or {}})
        try:
            await connection.send(payload)
        except (OSError, WebSocketException) as exc:
            raise BrowserUnavailable("browser_connection_lost") from exc
        while True:
            message = await self._receive(connection, method)
            if message.get("id") == message_id:
                if message.get("error") is not None:
                    raise BrowserActionFailed(f"browser_command_failed: {method}")
                result = message.get("result")
                if not isinstance(result, dict):
                    raise BrowserActionFailed(f"browser_invalid_response: {method}")
                return result
            if events is not None:
                events.append(message)

    async def _receive(self, connection: CdpConnection, method: str) -> dict[str, Any]:
        try:
            raw = await asyncio.wait_for(connection.recv(), timeout=self._timeout)
        except TimeoutError as exc:
            raise BrowserActionFailed(f"browser_timeout: {method}") from exc
        except (OSError, WebSocketException) as exc:
            raise BrowserUnavailable("browser_connection_lost") from exc
        return _decode_frame(raw)

    async def _await_load_event(
        self, connection: CdpConnection, events: list[dict[str, Any]]
    ) -> None:
        if any(message.get("method") == "Page.loadEventFired" for message in events):
            return
        loop = asyncio.get_running_loop()
        deadline = loop.time() + min(self._timeout, _LOAD_EVENT_WAIT_SECONDS)
        while True:
            remaining = deadline - loop.time()
            if remaining <= 0:
                return
            try:
                raw = await asyncio.wait_for(connection.recv(), timeout=remaining)
            except TimeoutError:
                return
            except (OSError, WebSocketException) as exc:
                raise BrowserUnavailable("browser_connection_lost") from exc
            if _decode_frame(raw).get("method") == "Page.loadEventFired":
                return

    async def _evaluate_value(self, connection: CdpConnection, expression: str) -> Any:
        outcome = await self._command(
            connection,
            "Runtime.evaluate",
            {"expression": expression, "returnByValue": True, "awaitPromise": True},
        )
        if outcome.get("exceptionDetails") is not None:
            raise BrowserActionFailed("browser_evaluate_failed")
        remote = outcome.get("result")
        if not isinstance(remote, dict):
            raise BrowserActionFailed("browser_invalid_evaluate_result")
        return remote.get("value")

    async def _evaluate_boolean(
        self, connection: CdpConnection, expression: str, label: str
    ) -> bool:
        value = await self._evaluate_value(connection, expression)
        if not isinstance(value, bool):
            raise BrowserActionFailed(f"browser_invalid_result: {label}")
        return value

    async def _page_identity(
        self, connection: CdpConnection
    ) -> tuple[str | None, str | None]:
        value = await self._evaluate_value(connection, _PAGE_IDENTITY_EXPRESSION)
        if not isinstance(value, dict):
            return None, None
        url = value.get("url")
        title = value.get("title")
        return (
            url if isinstance(url, str) and url else None,
            title if isinstance(title, str) else None,
        )


async def _close(connection: CdpConnection) -> None:
    try:
        await connection.close()
    except (OSError, WebSocketException) as exc:
        # Dropping the socket is enough for a per-action connection; the action result stands.
        _logger.warning("browser connection close failed error=%s", type(exc).__name__)


def _decode_frame(raw: str | bytes) -> dict[str, Any]:
    try:
        message = json.loads(raw)
    except (TypeError, ValueError) as exc:
        raise BrowserActionFailed("browser_invalid_frame") from exc
    if not isinstance(message, dict):
        raise BrowserActionFailed("browser_invalid_frame")
    return message


def _require_within_cap(payload: Any, max_bytes: int, label: str) -> None:
    if len(json.dumps(payload).encode("utf-8")) > max_bytes:
        raise BrowserActionFailed(f"browser_response_too_large: {label}")


def _validated_url(url: object) -> str:
    if not isinstance(url, str):
        raise BrowserInvalidInput("browser_navigate_invalid_url")
    target = url.strip()
    if not target or len(target) > _MAX_URL_CHARS:
        raise BrowserInvalidInput("browser_navigate_invalid_url")
    if any(ord(char) < 0x20 for char in target):
        raise BrowserInvalidInput("browser_navigate_invalid_url")
    try:
        parts = urlsplit(target)
    except ValueError as exc:
        raise BrowserInvalidInput("browser_navigate_invalid_url") from exc
    scheme = parts.scheme.lower()
    if scheme not in _HTTP_SCHEMES:
        raise BrowserInvalidInput(f"browser_navigate_invalid_scheme: {scheme or 'missing'}")
    if not parts.netloc:
        raise BrowserInvalidInput("browser_navigate_invalid_url")
    return target


def _validated_expression(expression: object) -> str:
    if not isinstance(expression, str) or not expression.strip():
        raise BrowserInvalidInput("browser_evaluate_requires_expression")
    if len(expression) > _MAX_EXPRESSION_CHARS:
        raise BrowserInvalidInput("browser_evaluate_expression_too_long")
    return expression


def _validated_selector(selector: object, label: str) -> str:
    if not isinstance(selector, str) or not selector.strip():
        raise BrowserInvalidInput(f"{label}_requires_selector")
    target = selector.strip()
    if len(target) > _MAX_SELECTOR_CHARS:
        raise BrowserInvalidInput(f"{label}_selector_too_long")
    return target


def _validated_text(text: object) -> str:
    if not isinstance(text, str):
        raise BrowserInvalidInput("browser_type_requires_text")
    if len(text) > _MAX_TEXT_CHARS:
        raise BrowserInvalidInput("browser_type_text_too_long")
    return text
