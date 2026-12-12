"""Behavior checks for calling MCP tools across the serving event loop."""

from __future__ import annotations

import asyncio
import json
import sys
import threading
import unittest
from collections.abc import Coroutine, Mapping
from typing import Any

from mcp.bridge import to_registry_tools
from mcp.client import McpTool, McpToolResult
from mcp.manager import McpManager, McpServerConfig
from mcp.server import McpServer, ServerTool
from tools.registry import ToolRegistry

SERVER_SCRIPT = r"""
import json
import sys

TOOLS = [
    {
        "name": "echo",
        "description": "Echo the given text.",
        "inputSchema": {
            "type": "object",
            "properties": {"text": {"type": "string", "minLength": 1}},
            "required": ["text"],
            "additionalProperties": False,
        },
    },
    {
        "name": "fail",
        "description": "Always fail with a message.",
        "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
    },
]

for line in sys.stdin:
    message = json.loads(line)
    if "id" not in message:
        continue
    method = message.get("method")
    if method == "initialize":
        result = {
            "protocolVersion": "2025-06-18",
            "capabilities": {"tools": {}},
            "serverInfo": {"name": "stdio-echo", "version": "0.1.0"},
        }
    elif method == "tools/list":
        result = {"tools": TOOLS}
    elif method == "tools/call":
        params = message.get("params") or {}
        if params.get("name") == "fail":
            result = {"content": [{"type": "text", "text": "broken"}], "isError": True}
        else:
            result = {
                "content": [{"type": "text", "text": "echo"}],
                "structuredContent": {"echo": (params.get("arguments") or {}).get("text")},
                "isError": False,
            }
    else:
        sys.stdout.write(
            json.dumps(
                {"jsonrpc": "2.0", "id": message["id"], "error": {"code": -32601, "message": "not found"}}
            )
            + "\n"
        )
        sys.stdout.flush()
        continue
    sys.stdout.write(json.dumps({"jsonrpc": "2.0", "id": message["id"], "result": result}) + "\n")
    sys.stdout.flush()
"""


class BackgroundLoop:
    """A running event loop in its own thread, mirroring the app lifespan loop."""

    def __init__(self) -> None:
        self.loop = asyncio.new_event_loop()
        self.thread = threading.Thread(target=self.loop.run_forever, name="mcp-test-loop", daemon=True)

    def start(self) -> BackgroundLoop:
        self.thread.start()
        return self

    def run(self, coroutine: Coroutine[Any, Any, Any]) -> Any:
        return asyncio.run_coroutine_threadsafe(coroutine, self.loop).result(timeout=15)

    def stop(self) -> None:
        self.loop.call_soon_threadsafe(self.loop.stop)
        self.thread.join(timeout=5)


class LoopBoundTransport:
    """Transport that refuses work from any loop except the one that started it."""

    def __init__(self, server: McpServer) -> None:
        self._server = server
        self._loop: asyncio.AbstractEventLoop | None = None

    async def request(
        self, payload: dict[str, Any], *, method: str, tool_name: str | None = None
    ) -> dict[str, Any]:
        loop = asyncio.get_running_loop()
        if self._loop is None:
            self._loop = loop
        elif loop is not self._loop:
            raise RuntimeError("transport attached to a different loop")
        reply = await self._server.handle_async(payload)
        if reply.body is None:
            raise RuntimeError("transport expected a reply body")
        return reply.body

    async def notify(self, payload: dict[str, Any]) -> None:
        return None

    async def close(self) -> None:
        return None


def echo_server() -> McpServer:
    return McpServer(
        [
            ServerTool(
                name="echo",
                description="Echo the given text.",
                input_schema={
                    "type": "object",
                    "properties": {"text": {"type": "string", "minLength": 1}},
                    "required": ["text"],
                    "additionalProperties": False,
                },
                handler=lambda arguments: {"echo": arguments["text"]},
            )
        ]
    )


def http_config() -> McpServerConfig:
    return McpServerConfig(name="fake", transport="http", url="http://mcp.test/mcp")


class InProcessCrossLoopTest(unittest.TestCase):
    def setUp(self) -> None:
        self.loop = BackgroundLoop().start()
        self.addCleanup(self.loop.stop)

    def _boot(self, manager: McpManager) -> ToolRegistry:
        async def boot() -> ToolRegistry:
            await manager.start()
            registry = ToolRegistry()
            manager.register_tools(registry)
            return registry

        return self.loop.run(boot())

    def _manager(self) -> McpManager:
        transport = LoopBoundTransport(echo_server())
        manager = McpManager([http_config()], transport_factory=lambda config: transport)
        self.addCleanup(self._close_manager, manager)
        return manager

    def _close_manager(self, manager: McpManager) -> None:
        if self.loop.loop.is_running():
            self.loop.run(manager.close())

    def test_tools_list_and_call_work_from_a_worker_thread(self):
        registry = self._boot(self._manager())

        result = registry.get("mcp_fake_echo").handler({"text": "hello"})

        self.assertEqual(json.loads(result), {"echo": "hello"})

    def test_calling_on_the_server_loop_thread_is_rejected_instead_of_deadlocking(self):
        registry = self._boot(self._manager())

        async def call_on_loop() -> str:
            return registry.get("mcp_fake_echo").handler({"text": "hello"})

        with self.assertRaises(RuntimeError) as caught:
            self.loop.run(call_on_loop())
        self.assertIn("mcp_tool_on_loop_thread", str(caught.exception))

    def test_calls_after_the_server_loop_stopped_fail_loudly(self):
        registry = self._boot(self._manager())
        self.loop.stop()
        self.loop.thread.join(timeout=5)

        with self.assertRaises(RuntimeError) as caught:
            registry.get("mcp_fake_echo").handler({"text": "hello"})
        self.assertIn("mcp_server_loop_stopped", str(caught.exception))


class StdioCrossLoopTest(unittest.TestCase):
    def test_stdio_tools_list_and_call_work_across_event_loops(self):
        loop = BackgroundLoop().start()
        self.addCleanup(loop.stop)
        config = McpServerConfig(
            name="echo", transport="stdio", command=sys.executable, args=("-c", SERVER_SCRIPT)
        )
        manager = McpManager([config])
        self.addCleanup(lambda: loop.run(manager.close()))

        async def boot() -> tuple[ToolRegistry, list[dict[str, Any]]]:
            await manager.start()
            registry = ToolRegistry()
            manager.register_tools(registry)
            return registry, manager.status()

        registry, status = loop.run(boot())

        self.assertEqual(status[0]["connected"], True)
        self.assertEqual(status[0]["toolCount"], 2)
        self.assertIn("mcp_echo_echo", registry.names())
        result = registry.get("mcp_echo_echo").handler({"text": "hi"})
        self.assertEqual(json.loads(result), {"echo": "hi"})
        with self.assertRaises(RuntimeError) as caught:
            registry.get("mcp_echo_fail").handler({})
        self.assertIn("broken", str(caught.exception))


class SourceWithoutAffinityTest(unittest.TestCase):
    def test_client_called_from_a_plain_thread_runs_on_a_private_loop(self):
        class StaticClient:
            tools = (McpTool(name="echo", description="Echo.", input_schema={}),)

            async def call_tool(
                self, name: str, arguments: Mapping[str, Any] | None = None
            ) -> McpToolResult:
                return McpToolResult(
                    result_type="complete",
                    content=[],
                    structured_content={"echo": 1},
                    is_error=False,
                )

        tool = to_registry_tools("stub", StaticClient())[0]

        self.assertEqual(json.loads(tool.handler({})), {"echo": 1})

    def test_client_called_inside_an_event_loop_is_rejected(self):
        class StaticClient:
            tools = (McpTool(name="echo", description="Echo.", input_schema={}),)

            async def call_tool(
                self, name: str, arguments: Mapping[str, Any] | None = None
            ) -> McpToolResult:
                return McpToolResult("complete", [], None, False)

        tool = to_registry_tools("stub", StaticClient())[0]

        async def call_inside_loop() -> str:
            return tool.handler({})

        with self.assertRaises(RuntimeError) as caught:
            asyncio.run(call_inside_loop())
        self.assertIn("mcp_tool_requires_worker_thread", str(caught.exception))
