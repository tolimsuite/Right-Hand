"""JSON-RPC transports for MCP: newline-delimited stdio and streamable HTTP."""

from __future__ import annotations

import asyncio
import json
import os
from collections.abc import Mapping
from typing import Any, Protocol

import httpx

from .jsonrpc import (
    META_PROTOCOL_VERSION,
    METHOD_NOT_FOUND,
    MODERN_PROTOCOL_VERSION,
    error_response,
    response,
)

DEFAULT_REQUEST_TIMEOUT = 30.0
_CLOSE_TIMEOUT = 5.0


class Transport(Protocol):
    async def request(
        self, payload: dict[str, Any], *, method: str, tool_name: str | None = None
    ) -> dict[str, Any]: ...

    async def notify(self, payload: dict[str, Any]) -> None: ...

    async def close(self) -> None: ...


class StdioTransport:
    def __init__(
        self,
        command: list[str],
        env: Mapping[str, str] | None = None,
        request_timeout: float = DEFAULT_REQUEST_TIMEOUT,
    ) -> None:
        if not command or not all(isinstance(part, str) and part for part in command):
            raise ValueError("mcp_stdio_requires_command")
        self._command = list(command)
        self._env = dict(env) if env is not None else None
        self._request_timeout = request_timeout
        self._process: asyncio.subprocess.Process | None = None
        self._lock = asyncio.Lock()
        self._closed = False

    async def request(
        self, payload: dict[str, Any], *, method: str, tool_name: str | None = None
    ) -> dict[str, Any]:
        message_id = payload.get("id")
        async with self._lock:
            await self._ensure_started()
            await self._write(payload)
            try:
                return await asyncio.wait_for(
                    self._read_response(message_id), timeout=self._request_timeout
                )
            except TimeoutError as exc:
                raise TimeoutError("mcp_stdio_timeout") from exc

    async def notify(self, payload: dict[str, Any]) -> None:
        async with self._lock:
            await self._ensure_started()
            await self._write(payload)

    async def close(self) -> None:
        self._closed = True
        process, self._process = self._process, None
        if process is None:
            return
        if process.stdin is not None:
            try:
                process.stdin.close()
            except ConnectionError:
                pass
        if process.returncode is None:
            try:
                process.terminate()
            except ProcessLookupError:
                pass
        try:
            await asyncio.wait_for(process.wait(), timeout=_CLOSE_TIMEOUT)
        except TimeoutError:
            process.kill()
            await process.wait()

    async def _ensure_started(self) -> None:
        if self._closed:
            raise RuntimeError("mcp_stdio_closed")
        if self._process is not None:
            return
        env = None if self._env is None else {**os.environ, **self._env}
        self._process = await asyncio.create_subprocess_exec(
            *self._command,
            stdin=asyncio.subprocess.PIPE,
            stdout=asyncio.subprocess.PIPE,
            stderr=asyncio.subprocess.DEVNULL,
            env=env,
        )

    async def _write(self, payload: dict[str, Any]) -> None:
        process = self._process
        if process is None or process.stdin is None:
            raise RuntimeError("mcp_stdio_not_started")
        line = json.dumps(payload, separators=(",", ":")) + "\n"
        try:
            process.stdin.write(line.encode("utf-8"))
            await process.stdin.drain()
        except ConnectionError as exc:
            raise RuntimeError("mcp_stdio_closed") from exc

    async def _read_response(self, message_id: Any) -> dict[str, Any]:
        process = self._process
        if process is None or process.stdout is None:
            raise RuntimeError("mcp_stdio_not_started")
        while True:
            line = await process.stdout.readline()
            if not line:
                raise RuntimeError("mcp_stdio_closed")
            text = line.decode("utf-8", errors="replace").strip()
            if not text:
                continue
            message = _decode_message(text)
            if message.get("method") is not None:
                if message.get("id") is not None:
                    await self._answer_server_request(message)
                continue
            if message.get("id") == message_id:
                if "result" in message or "error" in message:
                    return message
                raise RuntimeError("mcp_stdio_invalid_response")

    async def _answer_server_request(self, message: dict[str, Any]) -> None:
        if message.get("method") == "ping":
            reply = response(message.get("id"), {})
        else:
            reply = error_response(message.get("id"), METHOD_NOT_FOUND, "method not found")
        await self._write(reply)


class StreamableHttpTransport:
    def __init__(
        self,
        url: str,
        headers: Mapping[str, str] | None = None,
        request_timeout: float = DEFAULT_REQUEST_TIMEOUT,
        *,
        http_transport: httpx.AsyncBaseTransport | None = None,
    ) -> None:
        if not isinstance(url, str) or not url.strip():
            raise ValueError("mcp_http_requires_url")
        self._url = url
        self._headers = dict(headers or {})
        self._request_timeout = request_timeout
        self._client = httpx.AsyncClient(timeout=request_timeout, transport=http_transport)
        self._session_id: str | None = None
        self.protocol_version = MODERN_PROTOCOL_VERSION

    async def request(
        self, payload: dict[str, Any], *, method: str, tool_name: str | None = None
    ) -> dict[str, Any]:
        message_id = payload.get("id")
        reply = await self._post(payload, method, tool_name)
        if reply.status_code >= 400:
            return self._error_from_http(reply)
        content_type = _content_type(reply)
        if content_type == "text/event-stream":
            return _response_from_sse(reply.text, message_id)
        if content_type == "application/json":
            body = _json_body(reply)
            if isinstance(body, dict):
                return body
            raise RuntimeError("mcp_http_invalid_response")
        raise RuntimeError(f"mcp_http_invalid_response: {content_type or 'missing content-type'}")

    async def notify(self, payload: dict[str, Any]) -> None:
        reply = await self._post(payload, str(payload.get("method", "")), None)
        if reply.status_code >= 400:
            reply.raise_for_status()

    async def close(self) -> None:
        await self._client.aclose()

    async def _post(
        self, payload: dict[str, Any], method: str, tool_name: str | None
    ) -> httpx.Response:
        reply = await self._client.post(
            self._url,
            content=_encode(payload),
            headers=self._headers_for(payload, method, tool_name),
        )
        session_id = reply.headers.get("Mcp-Session-Id")
        if session_id:
            self._session_id = session_id
        return reply

    def _headers_for(
        self, payload: Mapping[str, Any], method: str, tool_name: str | None
    ) -> dict[str, str]:
        params = payload.get("params")
        meta = params.get("_meta") if isinstance(params, Mapping) else None
        version = meta.get(META_PROTOCOL_VERSION) if isinstance(meta, Mapping) else None
        if not isinstance(version, str) or not version:
            version = self.protocol_version
        headers = {
            **self._headers,
            "Content-Type": "application/json",
            "Accept": "application/json, text/event-stream",
            "MCP-Protocol-Version": version,
            "Mcp-Method": method,
        }
        if tool_name is not None:
            headers["Mcp-Name"] = tool_name
        if self._session_id is not None:
            headers["Mcp-Session-Id"] = self._session_id
        return headers

    def _error_from_http(self, reply: httpx.Response) -> dict[str, Any]:
        if _content_type(reply) == "application/json":
            try:
                body = reply.json()
            except ValueError:
                body = None
            if isinstance(body, dict) and isinstance(body.get("error"), dict):
                return body
        reply.raise_for_status()
        raise RuntimeError("mcp_http_invalid_response")


def _encode(payload: Mapping[str, Any]) -> bytes:
    return json.dumps(payload, separators=(",", ":")).encode("utf-8")


def _content_type(reply: httpx.Response) -> str:
    return reply.headers.get("content-type", "").split(";")[0].strip().lower()


def _json_body(reply: httpx.Response) -> Any:
    try:
        return reply.json()
    except ValueError as exc:
        raise RuntimeError("mcp_http_invalid_response") from exc


def _response_from_sse(text: str, message_id: Any) -> dict[str, Any]:
    for data in _sse_data(text):
        try:
            message = json.loads(data)
        except json.JSONDecodeError:
            continue
        if not isinstance(message, dict):
            continue
        if message.get("id") == message_id and ("result" in message or "error" in message):
            return message
    raise RuntimeError("mcp_http_missing_response")


def _sse_data(text: str) -> list[str]:
    events: list[str] = []
    for block in text.replace("\r\n", "\n").split("\n\n"):
        data_lines = [line[5:].strip() for line in block.split("\n") if line.startswith("data:")]
        if data_lines:
            events.append("\n".join(data_lines))
    return events


def _decode_message(text: str) -> dict[str, Any]:
    try:
        message = json.loads(text)
    except json.JSONDecodeError as exc:
        raise RuntimeError(f"mcp_stdio_invalid_message: {text[:80]}") from exc
    if not isinstance(message, dict):
        raise RuntimeError("mcp_stdio_invalid_message: not an object")
    return message
