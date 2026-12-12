"""Agent tools that drive the Chrome DevTools Protocol browser session."""

from __future__ import annotations

import asyncio
import threading
from collections.abc import Awaitable, Callable, Mapping
from typing import TYPE_CHECKING, Any

from tools.registry import Tool, ToolRegistry

from .session import BrowserSession, Connector

if TYPE_CHECKING:
    from config.settings import Settings

BROWSER_TOOL_NAMES = (
    "browser_click",
    "browser_evaluate",
    "browser_navigate",
    "browser_screenshot",
    "browser_type",
)

Action = Callable[[BrowserSession], Awaitable[dict[str, Any]]]

_LOOP_THREAD_NAME = "browser-cdp"


# One event loop per registered tool set keeps the CDP socket alive between sequential calls.
class _BrowserToolset:
    def __init__(self, session: BrowserSession) -> None:
        self._session = session
        self._guard = threading.Lock()
        self._loop: asyncio.AbstractEventLoop | None = None

    def call(self, action: Action) -> dict[str, Any]:
        try:
            asyncio.get_running_loop()
        except RuntimeError:
            pass
        else:
            raise RuntimeError("browser tool must be called outside an event loop")
        # Handlers are synchronous and may run on different threads; serialise one action per tool set.
        with self._guard:
            loop = self._ensure_loop()
            return asyncio.run_coroutine_threadsafe(action(self._session), loop).result()

    def _ensure_loop(self) -> asyncio.AbstractEventLoop:
        if self._loop is None:
            self._loop = asyncio.new_event_loop()
            threading.Thread(
                target=self._loop.run_forever, name=_LOOP_THREAD_NAME, daemon=True
            ).start()
        return self._loop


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
