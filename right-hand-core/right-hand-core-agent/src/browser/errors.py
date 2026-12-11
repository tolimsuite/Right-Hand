"""Stable browser automation error types."""

from __future__ import annotations


class BrowserError(Exception):
    code: str


class BrowserUnavailable(BrowserError):
    code = "BROWSER_UNAVAILABLE"


class BrowserActionFailed(BrowserError):
    code = "BROWSER_ACTION_FAILED"


class BrowserInvalidInput(BrowserError):
    code = "BROWSER_INVALID_INPUT"
