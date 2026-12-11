"""Agent tools that drive the Chrome DevTools Protocol browser session."""

from __future__ import annotations

import asyncio
import threading
from collections.abc import Callable, Coroutine, Mapping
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

Action = Callable[[], Coroutine[Any, Any, dict[str, Any]]]


def browser_tools(settings: Settings, *, connect: Connector | None = None) -> list[Tool]:
    if settings.browser_cdp_url is None:
        return []
    session = BrowserSession(
        settings.browser_cdp_url,
        timeout_seconds=settings.browser_timeout_seconds,
        max_response_bytes=settings.browser_max_response_bytes,
        connect=connect,
    )
    guard = threading.Lock()

    def click(args: Mapping[str, Any]) -> dict[str, Any]:
        return _run(guard, lambda: session.click(args.get("selector")))

    def evaluate(args: Mapping[str, Any]) -> dict[str, Any]:
        return _run(guard, lambda: session.evaluate(args.get("expression")))

    def navigate(args: Mapping[str, Any]) -> dict[str, Any]:
        return _run(guard, lambda: session.navigate(args.get("url")))

    def screenshot(args: Mapping[str, Any]) -> dict[str, Any]:
        return _run(guard, session.screenshot)

    def type_text(args: Mapping[str, Any]) -> dict[str, Any]:
        return _run(guard, lambda: session.type_text(args.get("selector"), args.get("text")))

    return [
        Tool(
            name="browser_click",
            description="Click the first element matching a CSS selector in the current page.",
            handler=click,
        ),
        Tool(
            name="browser_evaluate",
            description=(
                "Evaluate a JavaScript expression in the current page and return its JSON value."
            ),
            handler=evaluate,
        ),
        Tool(
            name="browser_navigate",
            description=(
                "Navigate the browser page to an http or https URL and report the final url and"
                " title."
            ),
            handler=navigate,
        ),
        Tool(
            name="browser_screenshot",
            description=(
                "Capture a PNG screenshot of the current page and return it base64 encoded."
            ),
            handler=screenshot,
        ),
        Tool(
            name="browser_type",
            description=(
                "Set the value of the first element matching a CSS selector and dispatch input and"
                " change events."
            ),
            handler=type_text,
        ),
    ]


def register_browser_tools(
    registry: ToolRegistry, settings: Settings, *, connect: Connector | None = None
) -> list[Tool]:
    registered = browser_tools(settings, connect=connect)
    for tool in registered:
        registry.register(tool)
    return registered


def _run(guard: threading.Lock, action: Action) -> dict[str, Any]:
    try:
        asyncio.get_running_loop()
    except RuntimeError:
        pass
    else:
        raise RuntimeError("browser tool must be called outside an event loop")
    # Handlers are synchronous and may run on different threads; serialise one action per tool set.
    with guard:
        return asyncio.run(action())
