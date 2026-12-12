"""Bridge asynchronous MCP tools into the synchronous agent tool registry."""

from __future__ import annotations

import asyncio
import json
import re
import threading
from asyncio import AbstractEventLoop
from collections.abc import Mapping
from dataclasses import dataclass
from typing import Any, Protocol

from tools.registry import Tool

from .client import McpTool, McpToolResult

_MAX_DESCRIPTION = 300
_NAME_JOINER = re.compile(r"[^a-z0-9]+")


class McpToolSource(Protocol):
    @property
    def tools(self) -> tuple[McpTool, ...]: ...

    async def call_tool(
        self, name: str, arguments: Mapping[str, Any] | None = None
    ) -> McpToolResult: ...


@dataclass(frozen=True, slots=True)
class LoopAffinity:
    """The event loop an MCP client's transports are bound to, plus that loop's thread."""

    loop: AbstractEventLoop
    thread_id: int

    @classmethod
    def capture(cls) -> LoopAffinity:
        return cls(loop=asyncio.get_running_loop(), thread_id=threading.get_ident())


def to_registry_tools(
    server_name: str, client: McpToolSource, *, affinity: LoopAffinity | None = None
) -> list[Tool]:
    return [_bridge_tool(server_name, client, tool, affinity) for tool in client.tools]


def _bridge_tool(
    server_name: str,
    client: McpToolSource,
    tool: McpTool,
    affinity: LoopAffinity | None,
) -> Tool:
    description = tool.description.strip()[: _MAX_DESCRIPTION] or f"MCP tool {tool.name}"

    def handler(args: Mapping[str, Any]) -> str:
        return _call_sync(client, tool.name, dict(args), affinity)

    return Tool(
        name=_registry_name(server_name, tool.name),
        description=description,
        handler=handler,
        parameters=dict(tool.input_schema),
    )


def _call_sync(
    client: McpToolSource,
    tool_name: str,
    arguments: dict[str, Any],
    affinity: LoopAffinity | None,
) -> str:
    if affinity is not None:
        if not affinity.loop.is_running():
            raise RuntimeError(f"mcp_server_loop_stopped: {tool_name}")
        if threading.get_ident() == affinity.thread_id:
            raise RuntimeError(f"mcp_tool_on_loop_thread: {tool_name}")
        # The client's transports were created on the serving loop, so the call belongs to it.
        future = asyncio.run_coroutine_threadsafe(
            client.call_tool(tool_name, arguments), affinity.loop
        )
        return _render_outcome(future.result(), tool_name)
    _reject_running_loop(tool_name)
    return _render_outcome(asyncio.run(client.call_tool(tool_name, arguments)), tool_name)


def _reject_running_loop(tool_name: str) -> None:
    try:
        asyncio.get_running_loop()
    except RuntimeError:
        return
    raise RuntimeError(f"mcp_tool_requires_worker_thread: {tool_name}")


def _render_outcome(result: McpToolResult, tool_name: str) -> str:
    rendered = _render(result)
    if result.is_error:
        raise RuntimeError(rendered or f"mcp_tool_error: {tool_name}")
    return rendered


def _render(result: McpToolResult) -> str:
    if result.structured_content is not None:
        return json.dumps(result.structured_content)
    return "\n".join(_render_block(block) for block in result.content)


def _render_block(block: dict[str, Any]) -> str:
    block_type = block.get("type")
    if block_type == "text":
        text = block.get("text")
        return text if isinstance(text, str) else ""
    if block_type == "image":
        return f"[image {_mime(block)} {_size(block)}]"
    if block_type == "audio":
        return f"[audio {_mime(block)} {_size(block)}]"
    if block_type == "resource_link":
        return f"[resource_link {_uri(block)}]"
    if block_type == "resource":
        uri = _resource_uri(block)
        return f"[resource {uri}]" if uri else "[resource]"
    return f"[{block_type}]" if isinstance(block_type, str) else "[unknown]"


def _mime(block: Mapping[str, Any]) -> str:
    mime = block.get("mimeType")
    return mime if isinstance(mime, str) and mime else "unknown"


def _size(block: Mapping[str, Any]) -> str:
    data = block.get("data")
    if not isinstance(data, str):
        return "0B"
    byte_count = len(data) * 3 // 4
    if byte_count < 1024:
        return f"{byte_count}B"
    return f"{max(byte_count // 1024, 1)}KB"


def _uri(block: Mapping[str, Any]) -> str:
    uri = block.get("uri")
    if isinstance(uri, str) and uri:
        return uri
    name = block.get("name")
    return name if isinstance(name, str) and name else "unknown"


def _resource_uri(block: Mapping[str, Any]) -> str:
    resource = block.get("resource")
    if isinstance(resource, Mapping):
        uri = resource.get("uri")
        if isinstance(uri, str) and uri:
            return uri
    uri = block.get("uri")
    return uri if isinstance(uri, str) and uri else ""


def _registry_name(server_name: str, tool_name: str) -> str:
    return f"mcp_{_sanitize(server_name)}_{_sanitize(tool_name)}"


def _sanitize(text: str) -> str:
    cleaned = _NAME_JOINER.sub("_", text.lower()).strip("_")
    return cleaned or "unnamed"
