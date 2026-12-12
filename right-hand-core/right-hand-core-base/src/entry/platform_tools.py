"""Read-only MCP tools over the Java control-plane REST API."""

from __future__ import annotations

import json
import uuid
from collections.abc import Mapping
from typing import Any

import httpx

from config.api import API_PREFIX
from config.settings import Settings
from entry.mcp_tools import RequestScope
from mcp.server import ServerTool, ToolExecutionError

MAX_RESPONSE_BYTES = 256 * 1024
UNSCOPED = "*"
CANVAS_PATH = API_PREFIX + "/canvases/{canvasId}"
TASK_PATH = API_PREFIX + "/tasks/{taskId}"
CANVAS_SYNC_STATUS_PATH = API_PREFIX + "/canvases/{canvasId}/sync-status"
_SCOPE_HEADERS = (
    ("X-Team-Id", "team_id"),
    ("X-Agent-Id", "agent_id"),
    ("X-User-Id", "user_id"),
)


class PlatformHttpClientHolder:
    def __init__(self, timeout_seconds: float) -> None:
        self._timeout_seconds = timeout_seconds
        self._client: httpx.AsyncClient | None = None

    def get(self) -> httpx.AsyncClient:
        if self._client is None:
            self._client = httpx.AsyncClient(timeout=self._timeout_seconds)
        return self._client

    async def aclose(self) -> None:
        client = self._client
        if client is None:
            return
        self._client = None
        await client.aclose()


def build_platform_tools(
    settings: Settings, scope: RequestScope, client_holder: PlatformHttpClientHolder
) -> tuple[ServerTool, ...]:
    base_url = settings.request_base_url
    if base_url is None:
        return ()
    base = base_url.rstrip("/")
    headers = _scope_headers(scope)

    async def canvas_get(arguments: dict[str, Any]) -> dict[str, Any]:
        canvas_id = _uuid_argument("canvasId", arguments["canvasId"])
        url = f"{base}{CANVAS_PATH.format(canvasId=canvas_id)}"
        return await _read(client_holder.get(), url, headers, missing="canvas not found")

    async def task_get(arguments: dict[str, Any]) -> dict[str, Any]:
        task_id = _uuid_argument("taskId", arguments["taskId"])
        url = f"{base}{TASK_PATH.format(taskId=task_id)}"
        return await _read(client_holder.get(), url, headers, missing="task not found")

    async def canvas_sync_status(arguments: dict[str, Any]) -> dict[str, Any]:
        canvas_id = _uuid_argument("canvasId", arguments["canvasId"])
        url = f"{base}{CANVAS_SYNC_STATUS_PATH.format(canvasId=canvas_id)}"
        return await _read(client_holder.get(), url, headers, missing="canvas not found")

    return (
        ServerTool(
            name="canvas_get",
            description="Read one canvas document from the control plane by id.",
            input_schema=_identifier_schema("canvasId", "Canvas id (UUID)."),
            handler=canvas_get,
        ),
        ServerTool(
            name="task_get",
            description="Read the current state of one task from the control plane by id.",
            input_schema=_identifier_schema("taskId", "Task id (UUID)."),
            handler=task_get,
        ),
        ServerTool(
            name="canvas_sync_status",
            description="Read the edit leases and active task count of one canvas.",
            input_schema=_identifier_schema("canvasId", "Canvas id (UUID)."),
            handler=canvas_sync_status,
        ),
    )


async def _read(
    client: httpx.AsyncClient,
    url: str,
    headers: Mapping[str, str],
    *,
    missing: str,
) -> dict[str, Any]:
    try:
        async with client.stream("GET", url, headers=headers) as response:
            if response.status_code == 404:
                raise ToolExecutionError(missing)
            if not 200 <= response.status_code < 300:
                raise ToolExecutionError(f"platform request failed: HTTP {response.status_code}")
            body = await _body(response)
    except (httpx.HTTPError, httpx.InvalidURL) as error:
        raise ToolExecutionError("platform request failed") from error
    try:
        document = json.loads(body)
    except json.JSONDecodeError as error:
        raise ToolExecutionError("platform response is not JSON") from error
    if not isinstance(document, Mapping):
        raise ToolExecutionError("platform response is not a JSON object")
    return dict(document)


async def _body(response: httpx.Response) -> bytes:
    body = bytearray()
    async for chunk in response.aiter_bytes():
        body.extend(chunk)
        if len(body) > MAX_RESPONSE_BYTES:
            raise ToolExecutionError("platform response too large")
    return bytes(body)


def _uuid_argument(name: str, value: str) -> str:
    try:
        return str(uuid.UUID(value))
    except ValueError as error:
        raise ToolExecutionError(f"invalid arguments: '{name}' must be a UUID") from error


def _scope_headers(scope: RequestScope) -> dict[str, str]:
    # "*" marks an unscoped request in the entry scope; forward only concrete caller scope.
    values = {"team_id": scope.team_id, "agent_id": scope.agent_id, "user_id": scope.user_id}
    return {header: values[attribute] for header, attribute in _SCOPE_HEADERS if values[attribute] != UNSCOPED}


def _identifier_schema(name: str, description: str) -> dict[str, Any]:
    return {
        "type": "object",
        "properties": {name: {"type": "string", "minLength": 1, "description": description}},
        "required": [name],
        "additionalProperties": False,
    }
