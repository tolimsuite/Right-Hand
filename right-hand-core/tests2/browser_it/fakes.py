"""Fake CDP websocket connections shared by the browser tests."""

from __future__ import annotations

import asyncio
import json
from collections import deque
from collections.abc import Callable, Mapping, Sequence
from typing import Any

Responder = Callable[[dict[str, Any]], Sequence[dict[str, Any]]]


class FakeCdpConnection:
    def __init__(self, responder: Responder, on_close: Callable[[], None] | None = None) -> None:
        self._responder = responder
        self._on_close = on_close
        self._incoming: deque[str] = deque()
        self.sent: list[dict[str, Any]] = []
        self.closed = False

    async def send(self, message: str) -> None:
        payload = json.loads(message)
        self.sent.append(payload)
        for reply in self._responder(payload):
            self._incoming.append(json.dumps(reply))

    async def recv(self) -> str:
        if not self._incoming:
            await asyncio.Event().wait()
        return self._incoming.popleft()

    async def close(self) -> None:
        self.closed = True
        if self._on_close is not None:
            self._on_close()


class FakeConnector:
    def __init__(self, responder: Responder) -> None:
        self._responder = responder
        self.connections: list[FakeCdpConnection] = []
        self.endpoints: list[str] = []
        self.events: list[str] = []

    async def __call__(self, endpoint: str) -> FakeCdpConnection:
        self.endpoints.append(endpoint)
        index = len(self.connections)
        self.events.append(f"open:{index}")
        connection = FakeCdpConnection(
            self._responder, on_close=lambda: self.events.append(f"close:{index}")
        )
        self.connections.append(connection)
        return connection

    @property
    def frames(self) -> list[dict[str, Any]]:
        return [frame for connection in self.connections for frame in connection.sent]


def respond_with(results: Mapping[str, Any]) -> Responder:
    def responder(payload: dict[str, Any]) -> Sequence[dict[str, Any]]:
        return [{"id": payload["id"], "result": results.get(payload["method"], {})}]

    return responder


def fail_with(code: int, message: str) -> Responder:
    def responder(payload: dict[str, Any]) -> Sequence[dict[str, Any]]:
        return [{"id": payload["id"], "error": {"code": code, "message": message}}]

    return responder


def raise_connection_error(payload: dict[str, Any]) -> Sequence[dict[str, Any]]:
    raise OSError("connection lost")
