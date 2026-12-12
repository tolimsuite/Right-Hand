"""Configuration and lifecycle management for the agent's MCP servers."""

from __future__ import annotations

import json
import logging
import os
from collections.abc import Callable, Iterable, Mapping
from dataclasses import dataclass
from typing import Any

from tools.registry import Tool, ToolRegistry

from .bridge import LoopAffinity, to_registry_tools
from .client import McpClient, McpToolResult
from .transport import DEFAULT_REQUEST_TIMEOUT, StdioTransport, StreamableHttpTransport, Transport

_logger = logging.getLogger(__name__)

MCP_SERVERS_ENV = "RIGHT_HAND_MCP_SERVERS"
_TRANSPORT_KINDS = ("stdio", "http")


@dataclass(frozen=True, slots=True)
class McpServerConfig:
    name: str
    transport: str = "stdio"
    command: str | None = None
    url: str | None = None
    args: tuple[str, ...] = ()
    env: Mapping[str, str] | None = None
    headers: Mapping[str, str] | None = None
    request_timeout: float = DEFAULT_REQUEST_TIMEOUT

    def __post_init__(self) -> None:
        if not isinstance(self.name, str) or not self.name.strip():
            raise ValueError("mcp_invalid_config: name")
        if self.transport not in _TRANSPORT_KINDS:
            raise ValueError(f"mcp_invalid_config: transport {self.transport!r}")
        if self.transport == "stdio" and (
            not isinstance(self.command, str) or not self.command.strip()
        ):
            raise ValueError("mcp_invalid_config: command")
        if self.transport == "http" and (
            not isinstance(self.url, str) or not self.url.strip()
        ):
            raise ValueError("mcp_invalid_config: url")
        if isinstance(self.args, str) or not all(isinstance(part, str) for part in self.args):
            raise ValueError("mcp_invalid_config: args")
        object.__setattr__(self, "args", tuple(self.args))
        for field_name in ("env", "headers"):
            value = getattr(self, field_name)
            if value is not None and not isinstance(value, Mapping):
                raise ValueError(f"mcp_invalid_config: {field_name}")
        if (
            isinstance(self.request_timeout, bool)
            or not isinstance(self.request_timeout, (int, float))
            or self.request_timeout <= 0
        ):
            raise ValueError("mcp_invalid_config: request_timeout")
        object.__setattr__(self, "request_timeout", float(self.request_timeout))


def load_configs(raw: str | None = None) -> list[McpServerConfig]:
    text = raw if raw is not None else os.environ.get(MCP_SERVERS_ENV)
    if text is None or not text.strip():
        return []
    try:
        document = json.loads(text)
    except json.JSONDecodeError as exc:
        raise ValueError("mcp_invalid_config_json") from exc
    if isinstance(document, list):
        entries: list[tuple[str | None, Any]] = [(None, item) for item in document]
    elif isinstance(document, Mapping):
        entries = list(document.items())
    else:
        raise ValueError("mcp_invalid_config_json")
    return [_config_from_entry(key, entry) for key, entry in entries]


def _config_from_entry(key: str | None, entry: Any) -> McpServerConfig:
    if not isinstance(entry, Mapping):
        raise ValueError("mcp_invalid_config: entry")
    name = entry.get("name", key)
    if not isinstance(name, str) or not name.strip():
        raise ValueError("mcp_invalid_config: name")
    command = entry.get("command")
    if command is not None and (not isinstance(command, str) or not command.strip()):
        raise ValueError("mcp_invalid_config: command")
    url = entry.get("url")
    if url is not None and (not isinstance(url, str) or not url.strip()):
        raise ValueError("mcp_invalid_config: url")
    transport = entry.get("transport")
    if transport is None:
        transport = "stdio" if command else "http"
    if not isinstance(transport, str) or transport not in _TRANSPORT_KINDS:
        raise ValueError(f"mcp_invalid_config: transport {transport!r}")
    raw_args = entry.get("args", ())
    if not isinstance(raw_args, (list, tuple)) or not all(
        isinstance(item, str) for item in raw_args
    ):
        raise ValueError("mcp_invalid_config: args")
    timeout = entry.get("request_timeout", DEFAULT_REQUEST_TIMEOUT)
    if isinstance(timeout, bool) or not isinstance(timeout, (int, float)) or timeout <= 0:
        raise ValueError("mcp_invalid_config: request_timeout")
    return McpServerConfig(
        name=name,
        transport=transport,
        command=command,
        url=url,
        args=tuple(raw_args),
        env=_optional_text_map(entry.get("env"), "env"),
        headers=_optional_text_map(entry.get("headers"), "headers"),
        request_timeout=float(timeout),
    )


def _optional_text_map(value: Any, field_name: str) -> dict[str, str] | None:
    if value is None:
        return None
    if not isinstance(value, Mapping):
        raise ValueError(f"mcp_invalid_config: {field_name}")
    mapping: dict[str, str] = {}
    for key, item in value.items():
        if not isinstance(key, str) or not isinstance(item, str):
            raise ValueError(f"mcp_invalid_config: {field_name}")
        mapping[key] = item
    return mapping


TransportFactory = Callable[[McpServerConfig], Transport]


class McpManager:
    def __init__(
        self,
        configs: Iterable[McpServerConfig] = (),
        *,
        transport_factory: TransportFactory | None = None,
    ) -> None:
        self._configs = tuple(configs)
        names = [config.name for config in self._configs]
        if len(set(names)) != len(names):
            raise ValueError("mcp_duplicate_server_name")
        self._transport_factory = transport_factory or _default_transport
        self._clients: dict[str, McpClient] = {}
        self._errors: dict[str, str] = {}
        self._affinity: LoopAffinity | None = None

    @property
    def configs(self) -> tuple[McpServerConfig, ...]:
        return self._configs

    async def start(self) -> None:
        # Transports bind asyncio primitives to this loop; tool calls must be scheduled back on it.
        self._affinity = LoopAffinity.capture()
        for config in self._configs:
            if config.name in self._clients:
                continue
            await self._start_one(config)

    async def close(self) -> None:
        for client in self._clients.values():
            await _close_quietly(client)
        self._clients.clear()
        self._affinity = None

    async def call(
        self, server: str, tool: str, arguments: Mapping[str, Any] | None = None
    ) -> McpToolResult:
        client = self._clients.get(server)
        if client is None:
            if server in self._errors:
                raise RuntimeError(f"mcp_server_not_connected: {server}")
            raise LookupError(f"mcp_server_unknown: {server}")
        return await client.call_tool(tool, arguments)

    def register_tools(
        self, registry: ToolRegistry, *, allow: Callable[[str], bool] | None = None
    ) -> list[Tool]:
        registered: list[Tool] = []
        for name, client in self._clients.items():
            for tool in to_registry_tools(name, client, affinity=self._affinity):
                if allow is not None and not allow(tool.name):
                    continue
                registry.register(tool)
                registered.append(tool)
        return registered

    def status(self) -> list[dict[str, Any]]:
        entries: list[dict[str, Any]] = []
        for config in self._configs:
            client = self._clients.get(config.name)
            if client is None:
                entries.append(
                    {
                        "name": config.name,
                        "connected": False,
                        "mode": None,
                        "protocolVersion": None,
                        "toolCount": 0,
                        "error": self._errors.get(config.name, "not started"),
                    }
                )
                continue
            entries.append(
                {
                    "name": config.name,
                    "connected": True,
                    "mode": "legacy" if client.legacy else "modern",
                    "protocolVersion": client.protocol_version,
                    "toolCount": len(client.tools),
                }
            )
        return entries

    async def _start_one(self, config: McpServerConfig) -> None:
        client: McpClient | None = None
        try:
            client = McpClient(self._transport_factory(config), config.name)
            await client.connect()
            await client.list_tools()
        except Exception as exc:
            # One unreachable server must not take the other MCP servers down.
            _logger.warning("mcp server unavailable name=%s error=%s", config.name, type(exc).__name__)
            if client is not None:
                await _close_quietly(client)
            self._errors[config.name] = str(exc) or type(exc).__name__
            return
        self._clients[config.name] = client
        self._errors.pop(config.name, None)


async def _close_quietly(client: McpClient) -> None:
    try:
        await client.close()
    except Exception as exc:
        # Shutdown failures are logged, not raised, so one bad server cannot block the rest.
        _logger.warning("mcp client close failed error=%s", type(exc).__name__)


def _default_transport(config: McpServerConfig) -> Transport:
    if config.transport == "http":
        return StreamableHttpTransport(
            config.url or "",
            headers=config.headers,
            request_timeout=config.request_timeout,
        )
    if not isinstance(config.command, str) or not config.command:
        raise ValueError("mcp_invalid_config: command")
    return StdioTransport(
        [config.command, *config.args],
        env=config.env,
        request_timeout=config.request_timeout,
    )
