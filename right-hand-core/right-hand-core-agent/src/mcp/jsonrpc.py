"""JSON-RPC 2.0 envelopes for the stateless MCP protocol and its legacy handshake."""

from __future__ import annotations

from collections.abc import Mapping
from itertools import count
from typing import Any

MODERN_PROTOCOL_VERSION = "2026-07-28"
LEGACY_PROTOCOL_VERSION = "2025-06-18"

META_PROTOCOL_VERSION = "io.modelcontextprotocol/protocolVersion"
META_CLIENT_CAPABILITIES = "io.modelcontextprotocol/clientCapabilities"
META_CLIENT_INFO = "io.modelcontextprotocol/clientInfo"

PARSE_ERROR = -32700
INVALID_REQUEST = -32600
METHOD_NOT_FOUND = -32601
INVALID_PARAMS = -32602
INTERNAL_ERROR = -32603
UNSUPPORTED_PROTOCOL_VERSION = -32022

_message_ids = count(1)


def new_id() -> int:
    return next(_message_ids)


class McpError(Exception):
    def __init__(self, code: int, message: str, data: Any = None) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.data = data


def request(
    message_id: int | str,
    method: str,
    params: Mapping[str, Any] | None = None,
    *,
    modern: bool,
    protocol_version: str = MODERN_PROTOCOL_VERSION,
    client_info: Mapping[str, str] | None = None,
) -> dict[str, Any]:
    message_params: dict[str, Any] = dict(params or {})
    if modern:
        meta: dict[str, Any] = {
            META_PROTOCOL_VERSION: protocol_version,
            META_CLIENT_CAPABILITIES: {},
        }
        if client_info:
            meta[META_CLIENT_INFO] = dict(client_info)
        message_params["_meta"] = meta
    return {"jsonrpc": "2.0", "id": message_id, "method": method, "params": message_params}


def notification(method: str, params: Mapping[str, Any] | None = None) -> dict[str, Any]:
    message: dict[str, Any] = {"jsonrpc": "2.0", "method": method}
    if params is not None:
        message["params"] = dict(params)
    return message


def response(message_id: Any, result: Mapping[str, Any] | None = None) -> dict[str, Any]:
    return {"jsonrpc": "2.0", "id": message_id, "result": dict(result or {})}


def error_response(message_id: Any, code: int, message: str) -> dict[str, Any]:
    return {"jsonrpc": "2.0", "id": message_id, "error": {"code": code, "message": message}}


def result_of(payload: Mapping[str, Any]) -> dict[str, Any]:
    error = payload.get("error")
    if error is not None:
        raise _error_of(error)
    result = payload.get("result")
    if result is None:
        return {}
    if not isinstance(result, Mapping):
        raise RuntimeError("mcp_invalid_response")
    return dict(result)


def unsupported_protocol_versions(error: McpError) -> tuple[str, ...] | None:
    if error.code != UNSUPPORTED_PROTOCOL_VERSION:
        return None
    data = error.data
    if not isinstance(data, Mapping):
        return ()
    advertised = data.get("supportedVersions", data.get("supported"))
    if not isinstance(advertised, (list, tuple)):
        return ()
    return tuple(item for item in advertised if isinstance(item, str) and item)


def _error_of(error: Any) -> McpError:
    if not isinstance(error, Mapping):
        return McpError(INTERNAL_ERROR, "mcp_invalid_error_response")
    code = error.get("code")
    message = error.get("message")
    return McpError(
        code if isinstance(code, int) else INTERNAL_ERROR,
        message if isinstance(message, str) else "mcp_error",
        error.get("data"),
    )
