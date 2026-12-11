"""Stateless MCP client with version discovery and a legacy handshake fallback."""

from __future__ import annotations

from collections.abc import Iterable, Mapping
from dataclasses import dataclass
from typing import Any

from . import jsonrpc
from .jsonrpc import McpError
from .transport import Transport

SUPPORTED_PROTOCOL_VERSIONS = (
    jsonrpc.MODERN_PROTOCOL_VERSION,
    jsonrpc.LEGACY_PROTOCOL_VERSION,
)
MAX_TOOL_PAGES = 20

DEFAULT_CLIENT_INFO = {"name": "right-hand-core-agent", "version": "0.1.0"}


@dataclass(frozen=True, slots=True)
class McpTool:
    name: str
    description: str
    input_schema: dict[str, Any]


@dataclass(frozen=True, slots=True)
class McpToolResult:
    result_type: str
    content: list[dict[str, Any]]
    structured_content: dict[str, Any] | None
    is_error: bool


class McpClient:
    def __init__(
        self,
        transport: Transport,
        server_name: str,
        client_info: Mapping[str, str] | None = None,
    ) -> None:
        if not isinstance(server_name, str) or not server_name.strip():
            raise ValueError("mcp_client_requires_server_name")
        self._transport = transport
        self._server_name = server_name
        self._client_info = dict(client_info) if client_info else dict(DEFAULT_CLIENT_INFO)
        self.protocol_version: str | None = None
        self.legacy = False
        self._tools: tuple[McpTool, ...] = ()

    @property
    def server_name(self) -> str:
        return self._server_name

    @property
    def connected(self) -> bool:
        return self.protocol_version is not None

    @property
    def tools(self) -> tuple[McpTool, ...]:
        return self._tools

    async def connect(self) -> None:
        if self.connected:
            return
        chosen = await self._discover()
        if chosen is not None:
            self._activate(chosen)
            return
        await self._legacy_initialize()

    async def list_tools(self) -> list[McpTool]:
        self._require_connected()
        tools: list[McpTool] = []
        cursor: str | None = None
        for _ in range(MAX_TOOL_PAGES):
            params = {"cursor": cursor} if cursor else None
            result = await self._call("tools/list", params)
            raw_tools = result.get("tools")
            if raw_tools is not None and not isinstance(raw_tools, list):
                raise RuntimeError("mcp_invalid_tools_result")
            for item in raw_tools or []:
                tools.append(_tool_of(item))
            next_cursor = result.get("nextCursor")
            if not isinstance(next_cursor, str) or not next_cursor:
                self._tools = tuple(tools)
                return tools
            cursor = next_cursor
        raise RuntimeError("mcp_tools_pagination_limit")

    async def call_tool(
        self, name: str, arguments: Mapping[str, Any] | None = None
    ) -> McpToolResult:
        self._require_connected()
        if not isinstance(name, str) or not name.strip():
            raise ValueError("mcp_tool_name_required")
        params: dict[str, Any] = {"name": name}
        if arguments is not None:
            params["arguments"] = dict(arguments)
        result = await self._call("tools/call", params, tool_name=name)
        return _tool_result_of(result)

    async def ping(self) -> dict[str, Any]:
        self._require_connected()
        return await self._call("ping", None)

    async def close(self) -> None:
        await self._transport.close()
        self.protocol_version = None
        self.legacy = False
        self._tools = ()

    async def _discover(self) -> str | None:
        version = jsonrpc.MODERN_PROTOCOL_VERSION
        try:
            result = await self._send("server/discover", {}, modern=True, protocol_version=version)
        except McpError as exc:
            advertised = jsonrpc.unsupported_protocol_versions(exc)
            if advertised is None:
                return None
            chosen = _choose_version(advertised)
            if chosen is None:
                raise RuntimeError("mcp_no_common_protocol_version") from exc
            try:
                retry = await self._send(
                    "server/discover", {}, modern=True, protocol_version=chosen
                )
            except McpError as retry_exc:
                raise RuntimeError("mcp_discovery_failed") from retry_exc
            return _choose_version(_supported_versions(retry, fallback=chosen)) or chosen
        except Exception:
            # Any failed probe means the server predates discovery; fall back to initialize.
            return None
        offered = _choose_version(_supported_versions(result, fallback=version))
        if offered is None:
            raise RuntimeError("mcp_no_common_protocol_version")
        return offered

    async def _legacy_initialize(self) -> None:
        self._apply_transport_version(jsonrpc.LEGACY_PROTOCOL_VERSION)
        params = {
            "protocolVersion": jsonrpc.LEGACY_PROTOCOL_VERSION,
            "capabilities": {},
            "clientInfo": dict(self._client_info),
        }
        result = await self._send("initialize", params, modern=False)
        version = result.get("protocolVersion")
        negotiated = (
            version if isinstance(version, str) and version else jsonrpc.LEGACY_PROTOCOL_VERSION
        )
        self.legacy = True
        self._activate(negotiated)
        await self._transport.notify(jsonrpc.notification("notifications/initialized"))

    async def _call(
        self,
        method: str,
        params: Mapping[str, Any] | None,
        *,
        tool_name: str | None = None,
    ) -> dict[str, Any]:
        return await self._send(method, params, modern=not self.legacy, tool_name=tool_name)

    async def _send(
        self,
        method: str,
        params: Mapping[str, Any] | None,
        *,
        modern: bool,
        protocol_version: str | None = None,
        tool_name: str | None = None,
    ) -> dict[str, Any]:
        version = (
            protocol_version or self.protocol_version or jsonrpc.MODERN_PROTOCOL_VERSION
        )
        payload = jsonrpc.request(
            jsonrpc.new_id(),
            method,
            params,
            modern=modern,
            protocol_version=version,
            client_info=self._client_info,
        )
        reply = await self._transport.request(payload, method=method, tool_name=tool_name)
        return jsonrpc.result_of(reply)

    def _activate(self, version: str) -> None:
        self.protocol_version = version
        self._apply_transport_version(version)

    def _apply_transport_version(self, version: str) -> None:
        if hasattr(self._transport, "protocol_version"):
            self._transport.protocol_version = version

    def _require_connected(self) -> None:
        if not self.connected:
            raise RuntimeError("mcp_client_not_connected")


def _tool_of(item: Any) -> McpTool:
    if not isinstance(item, Mapping):
        raise RuntimeError("mcp_invalid_tool_definition")
    name = item.get("name")
    if not isinstance(name, str) or not name.strip():
        raise RuntimeError("mcp_invalid_tool_definition")
    description = item.get("description")
    schema = item.get("inputSchema")
    return McpTool(
        name=name,
        description=description if isinstance(description, str) else "",
        input_schema=dict(schema) if isinstance(schema, Mapping) else {},
    )


def _tool_result_of(result: Mapping[str, Any]) -> McpToolResult:
    raw_content = result.get("content")
    content = (
        [dict(block) for block in raw_content if isinstance(block, Mapping)]
        if isinstance(raw_content, list)
        else []
    )
    structured = result.get("structuredContent")
    result_type = result.get("resultType")
    return McpToolResult(
        result_type=result_type if isinstance(result_type, str) and result_type else "complete",
        content=content,
        structured_content=dict(structured) if isinstance(structured, Mapping) else None,
        is_error=bool(result.get("isError", False)),
    )


def _choose_version(versions: Iterable[str]) -> str | None:
    offered = tuple(versions)
    for candidate in SUPPORTED_PROTOCOL_VERSIONS:
        if candidate in offered:
            return candidate
    return None


def _supported_versions(
    result: Mapping[str, Any], *, fallback: str | None = None
) -> tuple[str, ...]:
    raw = result.get("supportedVersions")
    versions = (
        tuple(item for item in raw if isinstance(item, str) and item)
        if isinstance(raw, list)
        else ()
    )
    if versions:
        return versions
    single = result.get("protocolVersion")
    if isinstance(single, str) and single:
        return (single,)
    return () if fallback is None else (fallback,)
