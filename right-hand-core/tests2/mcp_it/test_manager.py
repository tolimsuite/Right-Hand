"""Behavior checks for MCP server configuration and manager lifecycle."""

import asyncio
import os
import unittest
from unittest.mock import patch

from mcp.client import McpToolResult
from mcp.manager import McpManager, McpServerConfig, load_configs
from mcp_it.fakes import FakeTransport, fail, ok
from tools.registry import ToolCall, ToolRegistry


def modern_server(payload: dict) -> dict:
    method = payload["method"]
    if method == "server/discover":
        return ok(payload, {"supportedVersions": ["2026-07-28"]})
    if method == "tools/list":
        return ok(
            payload,
            {"tools": [{"name": "echo", "description": "Echo input.", "inputSchema": {}}]},
        )
    if method == "tools/call":
        return ok(payload, {"content": [{"type": "text", "text": "pong"}]})
    raise AssertionError(f"unexpected method {method}")


def legacy_server(payload: dict) -> dict:
    method = payload["method"]
    if method == "server/discover":
        return fail(payload, -32601, "method not found")
    if method == "initialize":
        return ok(payload, {"protocolVersion": "2025-06-18"})
    if method == "tools/list":
        return ok(payload, {"tools": []})
    raise AssertionError(f"unexpected method {method}")


class McpServerConfigTest(unittest.TestCase):
    def test_transport_specific_fields_are_required(self):
        with self.assertRaises(ValueError) as stdio_error:
            McpServerConfig(name="a", transport="stdio")
        with self.assertRaises(ValueError) as http_error:
            McpServerConfig(name="a", transport="http")
        with self.assertRaises(ValueError) as kind_error:
            McpServerConfig(name="a", transport="socket", command="python3")
        with self.assertRaises(ValueError) as name_error:
            McpServerConfig(name="  ", command="python3")

        self.assertEqual(str(stdio_error.exception), "mcp_invalid_config: command")
        self.assertEqual(str(http_error.exception), "mcp_invalid_config: url")
        self.assertIn("mcp_invalid_config: transport", str(kind_error.exception))
        self.assertEqual(str(name_error.exception), "mcp_invalid_config: name")

    def test_args_and_timeouts_are_normalized(self):
        config = McpServerConfig(name="a", command="python3", args=["-m", "server"], request_timeout=5)

        self.assertEqual(config.args, ("-m", "server"))
        self.assertEqual(config.request_timeout, 5.0)

    def test_load_configs_reads_list_and_mapping_documents(self):
        listed = load_configs(
            '[{"name": "canvas", "command": "python3", "args": ["-m", "server"],'
            ' "env": {"A": "1"}, "request_timeout": 5}]'
        )

        self.assertEqual(len(listed), 1)
        self.assertEqual(listed[0].name, "canvas")
        self.assertEqual(listed[0].transport, "stdio")
        self.assertEqual(listed[0].command, "python3")
        self.assertEqual(listed[0].args, ("-m", "server"))
        self.assertEqual(dict(listed[0].env), {"A": "1"})
        self.assertEqual(listed[0].request_timeout, 5.0)

        mapped = load_configs(
            '{"canvas": {"command": "python3"},'
            ' "remote": {"url": "https://mcp.example/rpc", "headers": {"Authorization": "x"}}}'
        )

        self.assertEqual([config.name for config in mapped], ["canvas", "remote"])
        self.assertEqual(mapped[0].transport, "stdio")
        self.assertEqual(mapped[1].transport, "http")
        self.assertEqual(dict(mapped[1].headers), {"Authorization": "x"})

    def test_load_configs_prefers_explicit_raw_and_falls_back_to_the_environment(self):
        self.assertEqual(load_configs("[]"), [])
        self.assertEqual(load_configs("   "), [])
        with patch.dict(os.environ, {"RIGHT_HAND_MCP_SERVERS": '[{"name": "e", "command": "true"}]'}):
            configs = load_configs()
        self.assertEqual([config.name for config in configs], ["e"])

    def test_invalid_documents_and_entries_are_rejected(self):
        for raw in ("not json", '"text"', "[42]", '[{"name": "a"}]', '[{"name": "a", "command": true}]'):
            with self.subTest(raw=raw):
                with self.assertRaises(ValueError):
                    load_configs(raw)

        with self.assertRaises(ValueError) as raised:
            load_configs("[")
        self.assertEqual(str(raised.exception), "mcp_invalid_config_json")

        with self.assertRaises(ValueError) as timeout_error:
            load_configs('[{"name": "a", "command": "x", "request_timeout": 0}]')
        self.assertEqual(str(timeout_error.exception), "mcp_invalid_config: request_timeout")


class McpManagerTest(unittest.IsolatedAsyncioTestCase):
    def _manager(self, names):
        def factory(config: McpServerConfig):
            if config.name == "broken":
                raise RuntimeError("spawn failed")
            return FakeTransport(modern_server if config.name == "modern" else legacy_server)

        return McpManager(
            [McpServerConfig(name=name, command="python3") for name in names],
            transport_factory=factory,
        )

    async def test_start_isolates_failures_and_reports_status(self):
        manager = self._manager(["modern", "legacy", "broken"])

        await manager.start()

        status = {entry["name"]: entry for entry in manager.status()}
        self.assertTrue(status["modern"]["connected"])
        self.assertEqual(status["modern"]["mode"], "modern")
        self.assertEqual(status["modern"]["protocolVersion"], "2026-07-28")
        self.assertEqual(status["modern"]["toolCount"], 1)
        self.assertEqual(status["legacy"]["mode"], "legacy")
        self.assertEqual(status["legacy"]["protocolVersion"], "2025-06-18")
        self.assertEqual(status["legacy"]["toolCount"], 0)
        self.assertFalse(status["broken"]["connected"])
        self.assertEqual(status["broken"]["error"], "spawn failed")
        self.assertNotIn("error", status["modern"])

        result = await manager.call("modern", "echo", {"text": "hi"})
        self.assertIsInstance(result, McpToolResult)
        self.assertEqual(result.content, [{"type": "text", "text": "pong"}])

        with self.assertRaises(RuntimeError) as not_connected:
            await manager.call("broken", "echo")
        self.assertEqual(str(not_connected.exception), "mcp_server_not_connected: broken")

        with self.assertRaises(LookupError) as unknown:
            await manager.call("missing", "echo")
        self.assertEqual(str(unknown.exception), "mcp_server_unknown: missing")

    async def test_close_disconnects_every_server(self):
        manager = self._manager(["modern"])
        await manager.start()

        await manager.close()

        self.assertEqual(
            manager.status(),
            [
                {
                    "name": "modern",
                    "connected": False,
                    "mode": None,
                    "protocolVersion": None,
                    "toolCount": 0,
                    "error": "not started",
                }
            ],
        )

    def test_status_before_start_reports_unstarted_servers(self):
        manager = self._manager(["modern"])

        self.assertEqual(manager.status()[0]["error"], "not started")
        self.assertFalse(manager.status()[0]["connected"])

    def test_duplicate_names_are_rejected(self):
        with self.assertRaises(ValueError) as raised:
            McpManager(
                [
                    McpServerConfig(name="same", command="a"),
                    McpServerConfig(name="same", command="b"),
                ]
            )
        self.assertEqual(str(raised.exception), "mcp_duplicate_server_name")


class McpManagerRegistryTest(unittest.TestCase):
    def test_register_tools_bridges_connected_servers(self):
        manager = McpManager(
            [McpServerConfig(name="srv", command="python3")],
            transport_factory=lambda config: FakeTransport(modern_server),
        )
        asyncio.run(manager.start())
        try:
            registry = ToolRegistry()
            registered = manager.register_tools(registry)

            self.assertEqual([tool.name for tool in registered], ["mcp_srv_echo"])
            self.assertEqual(registry.call(ToolCall(name="mcp_srv_echo", args={})), "pong")
        finally:
            asyncio.run(manager.close())
