"""Agent tools that drive the Chrome DevTools Protocol browser session."""

from __future__ import annotations

import asyncio
import atexit
import logging
import threading
from collections.abc import Awaitable, Callable, Mapping
from typing import TYPE_CHECKING, Any

from tools.registry import Tool, ToolRegistry

from .session import BrowserSession, Connector

if TYPE_CHECKING:
    from config.settings import Settings

_logger = logging.getLogger(__name__)

BROWSER_TOOL_NAMES = (
    "browser_click",
    "browser_evaluate",
    "browser_navigate",
    "browser_screenshot",
    "browser_type",
)

Action = Callable[[BrowserSession], Awaitable[dict[str, Any]]]

_LOOP_THREAD_NAME = "browser-cdp"
_SHUTDOWN_TIMEOUT_SECONDS = 5.0


class _BrowserLoop:
    """One process-wide event loop thread keeps loop-bound CDP sockets reusable across runs."""

    __slots__ = ("_guard", "_loop", "_thread")

    def __init__(self) -> None:
        self._guard = threading.Lock()
        self._loop: asyncio.AbstractEventLoop | None = None
        self._thread: threading.Thread | None = None

    def run(self, action: Action, session: BrowserSession) -> dict[str, Any]:
        return asyncio.run_coroutine_threadsafe(action(session), self._ensure()).result()

    def close(self) -> None:
        with self._guard:
            loop, thread = self._loop, self._thread
            self._loop, self._thread = None, None
        if loop is None:
            return
        loop.call_soon_threadsafe(loop.stop)
        if thread is not None:
            thread.join(timeout=_SHUTDOWN_TIMEOUT_SECONDS)
            if thread.is_alive():
                _logger.warning("browser loop thread did not stop within %ss", _SHUTDOWN_TIMEOUT_SECONDS)
                return
        loop.close()

    def _ensure(self) -> asyncio.AbstractEventLoop:
        with self._guard:
            if self._loop is None or self._loop.is_closed():
                loop = asyncio.new_event_loop()
                thread = threading.Thread(
                    target=loop.run_forever, name=_LOOP_THREAD_NAME, daemon=True
                )
                thread.start()
                self._loop, self._thread = loop, thread
            return self._loop


_BROWSER_LOOP = _BrowserLoop()
atexit.register(_BROWSER_LOOP.close)


def shutdown_browser_tools() -> None:
    _BROWSER_LOOP.close()


# The tool set serialises its own session; the shared loop lets every run reuse one thread.
class _BrowserToolset:
    def __init__(self, session: BrowserSession) -> None:
        self._session = session
        self._guard = threading.Lock()

    def call(self, action: Action) -> dict[str, Any]:
        try:
            asyncio.get_running_loop()
        except RuntimeError:
            pass
        else:
            raise RuntimeError("browser tool must be called outside an event loop")
        # Handlers are synchronous and may run on different threads; serialise one action per tool set.
        with self._guard:
            return _BROWSER_LOOP.run(action, self._session)


def browser_tools(settings: Settings, *, connect: Connector | None = None) -> list[Tool]:
    if settings.browser_cdp_url is None:
        return []
    toolset = _BrowserToolset(
        BrowserSession(
            settings.browser_cdp_url,
            timeout_seconds=settings.browser_timeout_seconds,
            max_response_bytes=settings.browser_max_response_bytes,
            connect=connect,
        )
    )

    def click(args: Mapping[str, Any]) -> dict[str, Any]:
        return toolset.call(lambda session: session.click(args.get("selector")))

    def evaluate(args: Mapping[str, Any]) -> dict[str, Any]:
        return toolset.call(lambda session: session.evaluate(args.get("expression")))

    def navigate(args: Mapping[str, Any]) -> dict[str, Any]:
        return toolset.call(lambda session: session.navigate(args.get("url")))

    def screenshot(args: Mapping[str, Any]) -> dict[str, Any]:
        return toolset.call(lambda session: session.screenshot())

    def type_text(args: Mapping[str, Any]) -> dict[str, Any]:
        return toolset.call(
            lambda session: session.type_text(args.get("selector"), args.get("text"))
        )

    return [
        Tool(
            name="browser_click",
            description="Click the first element matching a CSS selector in the current page.",
            handler=click,
            parameters=_selector_schema(),
        ),
        Tool(
            name="browser_evaluate",
            description=(
                "Evaluate a JavaScript expression in the current page and return its JSON value."
            ),
            handler=evaluate,
            parameters=_expression_schema(),
        ),
        Tool(
            name="browser_navigate",
            description=(
                "Navigate the browser page to an http or https URL and report the final url and"
                " title."
            ),
            handler=navigate,
            parameters=_navigate_schema(),
        ),
        Tool(
            name="browser_screenshot",
            description=(
                "Capture a PNG screenshot of the current page and return it base64 encoded."
            ),
            handler=screenshot,
            parameters={"type": "object", "properties": {}, "additionalProperties": False},
        ),
        Tool(
            name="browser_type",
            description=(
                "Set the value of the first element matching a CSS selector and dispatch input and"
                " change events."
            ),
            handler=type_text,
            parameters=_type_schema(),
        ),
    ]


def register_browser_tools(
    registry: ToolRegistry,
    settings: Settings,
    *,
    connect: Connector | None = None,
    allow: Callable[[str], bool] | None = None,
) -> list[Tool]:
    if settings.browser_cdp_url is None:
        return []
    allowed = {name for name in BROWSER_TOOL_NAMES if allow is None or allow(name)}
    if not allowed:
        return []
    registered = [tool for tool in browser_tools(settings, connect=connect) if tool.name in allowed]
    for tool in registered:
        registry.register(tool)
    return registered


def _selector_schema() -> dict[str, Any]:
    return {
        "type": "object",
        "properties": {
            "selector": {
                "type": "string",
                "minLength": 1,
                "description": "CSS selector of the target element.",
            }
        },
        "required": ["selector"],
        "additionalProperties": False,
    }


def _expression_schema() -> dict[str, Any]:
    return {
        "type": "object",
        "properties": {
            "expression": {
                "type": "string",
                "minLength": 1,
                "description": "JavaScript expression evaluated in the page.",
            }
        },
        "required": ["expression"],
        "additionalProperties": False,
    }


def _navigate_schema() -> dict[str, Any]:
    return {
        "type": "object",
        "properties": {
            "url": {
                "type": "string",
                "minLength": 1,
                "description": "Absolute http or https URL to load.",
            }
        },
        "required": ["url"],
        "additionalProperties": False,
    }


def _type_schema() -> dict[str, Any]:
    return {
        "type": "object",
        "properties": {
            "selector": {
                "type": "string",
                "minLength": 1,
                "description": "CSS selector of the target element.",
            },
            "text": {"type": "string", "description": "Text value to set."},
        },
        "required": ["selector", "text"],
        "additionalProperties": False,
    }
