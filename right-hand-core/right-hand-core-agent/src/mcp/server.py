"""Server-side MCP handler: stateless discovery, tool listing, and tool calls over JSON-RPC 2.0."""

from __future__ import annotations

import inspect
import json
import logging
import re
from collections.abc import Awaitable, Callable, Mapping, Sequence
from dataclasses import dataclass
from typing import Any

from . import jsonrpc
from .jsonrpc import (
    INTERNAL_ERROR,
    INVALID_PARAMS,
    INVALID_REQUEST,
    LEGACY_PROTOCOL_VERSION,
    META_CLIENT_CAPABILITIES,
    META_PROTOCOL_VERSION,
    METHOD_NOT_FOUND,
    MODERN_PROTOCOL_VERSION,
    UNSUPPORTED_PROTOCOL_VERSION,
)

_logger = logging.getLogger(__name__)

HEADER_MISMATCH = -32020
META_SERVER_INFO = "io.modelcontextprotocol/serverInfo"
SERVER_NAME = "right-hand-core"
SERVER_VERSION = "0.1.0"
SERVER_INSTRUCTIONS = (
    "Read-only access to knowledge pages, memory recall, the skill library, and the configured control plane."
)
SUPPORTED_PROTOCOL_VERSIONS = (MODERN_PROTOCOL_VERSION,)
TOOLS_PAGE_SIZE = 20
CACHE_TTL_MS = 300_000
CACHE_SCOPE = "public"

_TOOL_NAME = re.compile(r"^[A-Za-z0-9_.-]{1,128}$")
_STATUS_BY_CODE = {
    jsonrpc.PARSE_ERROR: 400,
    INVALID_REQUEST: 400,
    METHOD_NOT_FOUND: 404,
    INVALID_PARAMS: 400,
    INTERNAL_ERROR: 500,
    HEADER_MISMATCH: 400,
    UNSUPPORTED_PROTOCOL_VERSION: 400,
}


class ToolExecutionError(Exception):
    pass


@dataclass(frozen=True, slots=True)
class McpReply:
    body: dict[str, Any] | None
    status_code: int


@dataclass(frozen=True, slots=True)
class ServerTool:
    name: str
    description: str
    input_schema: dict[str, Any]
    handler: Callable[[dict[str, Any]], Mapping[str, Any] | Awaitable[Mapping[str, Any]]]

    def __post_init__(self) -> None:
        if not isinstance(self.name, str) or not _TOOL_NAME.match(self.name):
            raise ValueError(f"mcp_invalid_tool: name {self.name!r}")
        if not isinstance(self.description, str) or not self.description.strip():
            raise ValueError(f"mcp_invalid_tool: description {self.name}")
        if not callable(self.handler):
            raise ValueError(f"mcp_invalid_tool: handler {self.name}")
        _check_schema(self.name, self.input_schema)


@dataclass(frozen=True, slots=True)
class _ToolCall:
    request_id: Any
    tool: ServerTool
    arguments: dict[str, Any]
    modern: bool


class McpServer:
    def __init__(
        self,
        tools: Sequence[ServerTool],
        *,
        server_info: Mapping[str, str] | None = None,
        page_size: int = TOOLS_PAGE_SIZE,
    ) -> None:
        if isinstance(page_size, bool) or not isinstance(page_size, int) or page_size < 1:
            raise ValueError(f"mcp_invalid_page_size: {page_size!r}")
        ordered = tuple(sorted(tools, key=lambda tool: tool.name))
        names = [tool.name for tool in ordered]
        if len(set(names)) != len(names):
            raise ValueError("mcp_duplicate_tool_name")
        self._tools = ordered
        self._by_name = {tool.name: tool for tool in ordered}
        self._server_info = (
            dict(server_info) if server_info is not None else {"name": SERVER_NAME, "version": SERVER_VERSION}
        )
        self._page_size = page_size

    def handle(self, message: Any, *, protocol_header: str | None = None) -> McpReply:
        outcome = self._route(message, protocol_header=protocol_header)
        if isinstance(outcome, McpReply):
            return outcome
        if inspect.iscoroutinefunction(outcome.tool.handler):
            raise RuntimeError(f"mcp_async_handler: {outcome.tool.name} requires handle_async")
        return self._complete(outcome, lambda: outcome.tool.handler(outcome.arguments))

    async def handle_async(self, message: Any, *, protocol_header: str | None = None) -> McpReply:
        outcome = self._route(message, protocol_header=protocol_header)
        if isinstance(outcome, McpReply):
            return outcome
        return await self._complete_async(outcome)

    def _route(self, message: Any, *, protocol_header: str | None) -> McpReply | _ToolCall:
        if not isinstance(message, Mapping):
            return _error_reply(None, INVALID_REQUEST, "Invalid Request")
        request_id = message.get("id")
        notification = "id" not in message
        if not notification and not _valid_id(request_id):
            return _error_reply(None, INVALID_REQUEST, "Invalid Request")
        method = message.get("method")
        if message.get("jsonrpc") != "2.0" or not isinstance(method, str):
            return _error_reply(request_id, INVALID_REQUEST, "Invalid Request")
        params = message.get("params")
        if params is None:
            params = {}
        if not isinstance(params, Mapping):
            return _error_reply(request_id, INVALID_PARAMS, "Invalid params: params must be an object")
        if notification:
            return McpReply(body=None, status_code=202)
        if method == "initialize":
            return self._initialize(request_id)
        meta = params.get("_meta")
        modern = meta is not None
        if modern:
            rejection = _reject_unusable_meta(request_id, meta, protocol_header)
            if rejection is not None:
                return rejection
        if method == "server/discover":
            return _result_reply(request_id, self._modern_result(self._discover_fields()))
        if method == "tools/list":
            return self._list_tools(request_id, params, modern=modern)
        if method == "tools/call":
            return self._prepare_call(request_id, params, modern=modern)
        if method == "ping":
            result = self._modern_result({}) if modern else {}
            return _result_reply(request_id, result)
        return _error_reply(request_id, METHOD_NOT_FOUND, f"Method not found: {method}")

    def _initialize(self, request_id: Any) -> McpReply:
        result = {
            "protocolVersion": LEGACY_PROTOCOL_VERSION,
            "capabilities": _capabilities(),
            "serverInfo": dict(self._server_info),
        }
        return _result_reply(request_id, result)

    def _discover_fields(self) -> dict[str, Any]:
        return {
            "supportedVersions": list(SUPPORTED_PROTOCOL_VERSIONS),
            "capabilities": _capabilities(),
            "instructions": SERVER_INSTRUCTIONS,
            "ttlMs": CACHE_TTL_MS,
            "cacheScope": CACHE_SCOPE,
        }

    def _modern_result(self, result: Mapping[str, Any]) -> dict[str, Any]:
        return {"resultType": "complete", **result, "_meta": {META_SERVER_INFO: dict(self._server_info)}}

    def _list_tools(self, request_id: Any, params: Mapping[str, Any], *, modern: bool) -> McpReply:
        offset = 0
        cursor = params.get("cursor")
        if cursor is not None:
            if not isinstance(cursor, str) or not cursor.isdigit() or int(cursor) >= len(self._tools):
                return _error_reply(request_id, INVALID_PARAMS, f"Invalid params: unknown cursor {cursor!r}")
            offset = int(cursor)
        page = self._tools[offset : offset + self._page_size]
        result: dict[str, Any] = {"tools": [_tool_definition(tool) for tool in page]}
        next_offset = offset + len(page)
        if next_offset < len(self._tools):
            result["nextCursor"] = str(next_offset)
        if not modern:
            return _result_reply(request_id, result)
        result["ttlMs"] = CACHE_TTL_MS
        result["cacheScope"] = CACHE_SCOPE
        return _result_reply(request_id, self._modern_result(result))

    def _prepare_call(self, request_id: Any, params: Mapping[str, Any], *, modern: bool) -> McpReply | _ToolCall:
        name = params.get("name")
        if not isinstance(name, str) or not name.strip():
            return _error_reply(request_id, INVALID_PARAMS, "Invalid params: name is required")
        arguments = params.get("arguments")
        if arguments is None:
            arguments = {}
        if not isinstance(arguments, Mapping):
            return _error_reply(request_id, INVALID_PARAMS, "Invalid params: arguments must be an object")
        tool = self._by_name.get(name)
        if tool is None:
            return _error_reply(request_id, INVALID_PARAMS, f"Unknown tool: {name}")
        try:
            validated = _validated_arguments(tool, arguments)
        except ToolExecutionError as error:
            return _result_reply(request_id, self._tool_result(str(error), modern=modern, is_error=True))
        return _ToolCall(
            request_id=request_id,
            tool=tool,
            arguments=validated,
            modern=modern,
        )

    def _complete(self, call: _ToolCall, invoke: Callable[[], Any]) -> McpReply:
        try:
            structured = invoke()
            rendered = _render(structured)
        except Exception as error:
            return self._failure_reply(call, error)
        return self._success_reply(call, structured, rendered)

    async def _complete_async(self, call: _ToolCall) -> McpReply:
        try:
            structured = call.tool.handler(call.arguments)
            if inspect.isawaitable(structured):
                structured = await structured
            rendered = _render(structured)
        except Exception as error:
            return self._failure_reply(call, error)
        return self._success_reply(call, structured, rendered)

    def _success_reply(self, call: _ToolCall, structured: Mapping[str, Any], rendered: str) -> McpReply:
        return _result_reply(
            call.request_id,
            self._tool_result(rendered, modern=call.modern, is_error=False, structured=structured),
        )

    def _failure_reply(self, call: _ToolCall, error: Exception) -> McpReply:
        if isinstance(error, ToolExecutionError):
            return _result_reply(
                call.request_id,
                self._tool_result(str(error), modern=call.modern, is_error=True),
            )
        _logger.error("mcp tool call failed tool=%s error=%s", call.tool.name, type(error).__name__)
        return _error_reply(call.request_id, INTERNAL_ERROR, "Internal error")

    def _tool_result(
        self,
        text: str,
        *,
        modern: bool,
        is_error: bool,
        structured: Mapping[str, Any] | None = None,
    ) -> dict[str, Any]:
        result: dict[str, Any] = {"content": [{"type": "text", "text": text}], "isError": is_error}
        if structured is not None:
            result["structuredContent"] = structured
        return self._modern_result(result) if modern else result


def parse_error_reply() -> McpReply:
    return _error_reply(None, jsonrpc.PARSE_ERROR, "Parse error")


def _reject_unusable_meta(
    request_id: Any, meta: Any, protocol_header: str | None
) -> McpReply | None:
    if not isinstance(meta, Mapping):
        return _error_reply(request_id, INVALID_PARAMS, "Invalid params: _meta must be an object")
    version = meta.get(META_PROTOCOL_VERSION)
    if not isinstance(version, str) or not version:
        return _error_reply(
            request_id, INVALID_PARAMS, f"Invalid params: _meta.{META_PROTOCOL_VERSION} is required"
        )
    if not isinstance(meta.get(META_CLIENT_CAPABILITIES), Mapping):
        return _error_reply(
            request_id, INVALID_PARAMS, f"Invalid params: _meta.{META_CLIENT_CAPABILITIES} is required"
        )
    if protocol_header is not None and protocol_header != version:
        return _error_reply(
            request_id,
            HEADER_MISMATCH,
            f"Header mismatch: MCP-Protocol-Version {protocol_header!r} does not match body {version!r}",
        )
    if version not in SUPPORTED_PROTOCOL_VERSIONS:
        return _error_reply(
            request_id,
            UNSUPPORTED_PROTOCOL_VERSION,
            "Unsupported protocol version",
            data={"supported": list(SUPPORTED_PROTOCOL_VERSIONS), "requested": version},
        )
    return None


def _render(structured: Mapping[str, Any]) -> str:
    return json.dumps(structured, ensure_ascii=False, separators=(",", ":"))


def _validated_arguments(tool: ServerTool, arguments: Mapping[str, Any]) -> dict[str, Any]:
    properties = tool.input_schema.get("properties", {})
    if tool.input_schema.get("additionalProperties", True) is False:
        unknown = sorted(set(arguments) - set(properties))
        if unknown:
            names = ", ".join(repr(name) for name in unknown)
            raise ToolExecutionError(f"invalid arguments: unexpected {names}")
    for name in tool.input_schema.get("required", ()):
        if name not in arguments:
            raise ToolExecutionError(f"invalid arguments: '{name}' is required")
    validated: dict[str, Any] = {}
    for name, definition in properties.items():
        if name in arguments:
            _validate_value(name, definition, arguments[name])
            validated[name] = arguments[name]
        elif "default" in definition:
            validated[name] = definition["default"]
    return validated


def _validate_value(name: str, definition: Mapping[str, Any], value: Any) -> None:
    if definition["type"] == "string":
        if not isinstance(value, str):
            raise ToolExecutionError(f"invalid arguments: '{name}' must be a string")
        minimum_length = definition.get("minLength", 0)
        if len(value) < minimum_length:
            raise ToolExecutionError(
                f"invalid arguments: '{name}' must be at least {minimum_length} characters"
            )
        return
    if isinstance(value, bool) or not isinstance(value, int):
        raise ToolExecutionError(f"invalid arguments: '{name}' must be an integer")
    if "minimum" in definition and value < definition["minimum"]:
        raise ToolExecutionError(f"invalid arguments: '{name}' must be at least {definition['minimum']}")
    if "maximum" in definition and value > definition["maximum"]:
        raise ToolExecutionError(f"invalid arguments: '{name}' must be at most {definition['maximum']}")


def _check_schema(tool_name: str, schema: Any) -> None:
    if not isinstance(schema, Mapping) or schema.get("type") != "object":
        raise ValueError(f"mcp_invalid_tool_schema: {tool_name} must declare an object schema")
    properties = schema.get("properties", {})
    if not isinstance(properties, Mapping):
        raise ValueError(f"mcp_invalid_tool_schema: {tool_name}.properties")
    required = schema.get("required", ())
    if not isinstance(required, (list, tuple)) or not all(
        isinstance(name, str) and name in properties for name in required
    ):
        raise ValueError(f"mcp_invalid_tool_schema: {tool_name}.required")
    for property_name, definition in properties.items():
        _check_property(tool_name, property_name, definition)


def _check_property(tool_name: str, property_name: str, definition: Any) -> None:
    location = f"{tool_name}.{property_name}"
    if not isinstance(definition, Mapping) or definition.get("type") not in ("string", "integer"):
        raise ValueError(f"mcp_invalid_tool_schema: {location} type")
    for keyword in ("minLength", "minimum", "maximum"):
        value = definition.get(keyword)
        if value is not None and (isinstance(value, bool) or not isinstance(value, int)):
            raise ValueError(f"mcp_invalid_tool_schema: {location} {keyword}")
    if "default" in definition:
        try:
            _validate_value(property_name, definition, definition["default"])
        except ToolExecutionError as error:
            raise ValueError(f"mcp_invalid_tool_schema: {location} default") from error


def _tool_definition(tool: ServerTool) -> dict[str, Any]:
    return {"name": tool.name, "description": tool.description, "inputSchema": dict(tool.input_schema)}


def _capabilities() -> dict[str, Any]:
    return {"tools": {"listChanged": False}}


def _valid_id(value: Any) -> bool:
    return isinstance(value, str) or (isinstance(value, int) and not isinstance(value, bool))


def _result_reply(request_id: Any, result: Mapping[str, Any]) -> McpReply:
    return McpReply(body=jsonrpc.response(request_id, result), status_code=200)


def _error_reply(request_id: Any, code: int, message: str, data: Any = None) -> McpReply:
    envelope = jsonrpc.error_response(request_id, code, message)
    if data is not None:
        envelope["error"]["data"] = data
    return McpReply(body=envelope, status_code=_STATUS_BY_CODE.get(code, 500))
