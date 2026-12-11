"""Scripted httpx doubles for the control-plane MCP read tools."""

from __future__ import annotations

from collections.abc import AsyncIterator


class FakePlatformResponse:
    def __init__(self, status_code: int, chunks: tuple[bytes, ...]) -> None:
        self.status_code = status_code
        self._chunks = chunks

    async def aiter_bytes(self) -> AsyncIterator[bytes]:
        for chunk in self._chunks:
            yield chunk


class FakePlatformHttp:
    def __init__(
        self,
        *,
        status_code: int = 200,
        body: bytes = b"{}",
        chunks: tuple[bytes, ...] | None = None,
        error: Exception | None = None,
    ) -> None:
        self.status_code = status_code
        self.chunks = chunks if chunks is not None else (body,)
        self.error = error
        self.requests: list[dict[str, object]] = []
        self.timeouts: list[object] = []

    def __call__(self, *, timeout: object) -> FakePlatformClient:
        self.timeouts.append(timeout)
        return FakePlatformClient(self)

    def respond(self, method: str, url: str, headers: dict[str, str]) -> FakePlatformResponse:
        self.requests.append({"method": method, "url": url, "headers": headers})
        if self.error is not None:
            raise self.error
        return FakePlatformResponse(self.status_code, self.chunks)


class FakePlatformClient:
    def __init__(self, transport: FakePlatformHttp) -> None:
        self._transport = transport

    async def __aenter__(self) -> FakePlatformClient:
        return self

    async def __aexit__(self, *args: object) -> bool:
        return False

    def stream(self, method: str, url: str, *, headers: dict[str, str]) -> _FakeStreamContext:
        return _FakeStreamContext(self._transport.respond(method, url, headers))


class _FakeStreamContext:
    def __init__(self, response: FakePlatformResponse) -> None:
        self._response = response

    async def __aenter__(self) -> FakePlatformResponse:
        return self._response

    async def __aexit__(self, *args: object) -> bool:
        return False
