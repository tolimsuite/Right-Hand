"""Scripted transport doubles shared by the MCP client tests."""

from __future__ import annotations

from collections.abc import Callable, Mapping
from typing import Any


class FakeTransport:
    def __init__(self, responder: Callable[[dict[str, Any]], dict[str, Any]]) -> None:
        self.calls: list[dict[str, Any]] = []
        self.notifications: list[dict[str, Any]] = []
        self.closed = False
        self.protocol_version: str | None = None
        self._responder = responder

    async def request(
        self, payload: dict[str, Any], *, method: str, tool_name: str | None = None
    ) -> dict[str, Any]:
        self.calls.append({"payload": payload, "method": method, "tool_name": tool_name})
        return self._responder(payload)

    async def notify(self, payload: dict[str, Any]) -> None:
        self.notifications.append(payload)

    async def close(self) -> None:
        self.closed = True

    def methods(self) -> list[str]:
        return [call["method"] for call in self.calls]


def ok(payload: dict[str, Any], result: Mapping[str, Any]) -> dict[str, Any]:
    return {"jsonrpc": "2.0", "id": payload.get("id"), "result": dict(result)}


def fail(
    payload: dict[str, Any], code: int, message: str, data: Any = None
) -> dict[str, Any]:
    error: dict[str, Any] = {"code": code, "message": message}
    if data is not None:
        error["data"] = data
    return {"jsonrpc": "2.0", "id": payload.get("id"), "error": error}
