"""CDP browser automation for agent tools."""

from .errors import (
    BrowserActionFailed,
    BrowserError,
    BrowserInvalidInput,
    BrowserUnavailable,
)
from .session import BrowserSession
from .tools import BROWSER_TOOL_NAMES, browser_tools, register_browser_tools

__all__ = [
    "BROWSER_TOOL_NAMES",
    "BrowserActionFailed",
    "BrowserError",
    "BrowserInvalidInput",
    "BrowserSession",
    "BrowserUnavailable",
    "browser_tools",
    "register_browser_tools",
]
