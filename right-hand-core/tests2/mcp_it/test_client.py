"""Behavior checks for MCP negotiation, tool listing pagination, and tool calls."""

import unittest

from mcp.client import McpClient
from mcp.jsonrpc import META_PROTOCOL_VERSION, McpError
from mcp_it.fakes import FakeTransport, fail, ok


def modern_server(payload: dict) -> dict:
    method = payload["method"]
    params = payload.get("params") or {}
    if method == "server/discover":
        return ok(payload, {"supportedVersions": ["2026-07-28"]})
    if method == "tools/list":
        if params.get("cursor") == "page-2":
            return ok(
                payload,
                {
                    "tools": [
                        {"name": "read", "description": "Read a note.", "inputSchema": {"type": "string"}}
                    ]
                },
            )
        return ok(
            payload,
            {
                "tools": [
                    {"name": "search", "description": "Search notes.", "inputSchema": {"type": "object"}}
                ],
                "nextCursor": "page-2",
            },
        )
    if method == "tools/call":
        name = params.get("name")
        if name == "stats":
            return ok(payload, {"content": [], "structuredContent": {"count": 2}})
        if name == "broken":
            return ok(payload, {"content": [{"type": "text", "text": "boom"}], "isError": True})
        if name == "denied":
            return fail(payload, -32602, "invalid arguments")
        return ok(
            payload,
            {"resultType": "complete", "content": [{"type": "text", "text": "found"}]},
        )
    if method == "ping":
        return ok(payload, {})
    raise AssertionError(f"unexpected method {method}")


def _meta_version(payload: dict) -> str:
    return payload["params"]["_meta"][META_PROTOCOL_VERSION]


class ModernNegotiationTest(unittest.IsolatedAsyncioTestCase):
    async def test_connect_lists_paginated_tools_and_calls_tools(self):
        transport = FakeTransport(modern_server)
        client = McpClient(transport, "canvas")

        await client.connect()

        self.assertFalse(client.legacy)
        self.assertEqual(client.protocol_version, "2026-07-28")
        discover = transport.calls[0]
        self.assertEqual(discover["method"], "server/discover")
        self.assertIsNone(discover["tool_name"])
        self.assertEqual(_meta_version(discover["payload"]), "2026-07-28")
        meta = discover["payload"]["params"]["_meta"]
        self.assertEqual(meta["io.modelcontextprotocol/clientCapabilities"], {})
        self.assertEqual(meta["io.modelcontextprotocol/clientInfo"]["name"], "right-hand-core-agent")

        tools = await client.list_tools()

        self.assertEqual([tool.name for tool in tools], ["search", "read"])
        self.assertEqual(tools[0].description, "Search notes.")
        self.assertEqual(tools[0].input_schema, {"type": "object"})
        self.assertEqual(client.tools, tuple(tools))
        self.assertNotIn("cursor", transport.calls[1]["payload"]["params"])
        self.assertEqual(transport.calls[2]["payload"]["params"]["cursor"], "page-2")

        text = await client.call_tool("search", {"query": "harbour"})

        call = transport.calls[3]
        self.assertEqual(call["tool_name"], "search")
        self.assertEqual(call["payload"]["params"]["name"], "search")
        self.assertEqual(call["payload"]["params"]["arguments"], {"query": "harbour"})
        self.assertIn("_meta", call["payload"]["params"])
        self.assertEqual(text.result_type, "complete")
        self.assertEqual(text.content, [{"type": "text", "text": "found"}])
        self.assertIsNone(text.structured_content)
        self.assertFalse(text.is_error)

        structured = await client.call_tool("stats", {})

        self.assertEqual(structured.structured_content, {"count": 2})
        self.assertEqual(structured.content, [])

        error = await client.call_tool("broken", {})

        self.assertTrue(error.is_error)
        self.assertEqual(error.content, [{"type": "text", "text": "boom"}])

        self.assertEqual(await client.ping(), {})

    async def test_protocol_errors_on_tool_calls_raise_mcp_error(self):
        transport = FakeTransport(modern_server)
        client = McpClient(transport, "canvas")
        await client.connect()

        with self.assertRaises(McpError) as raised:
            await client.call_tool("denied", {})

        self.assertEqual(raised.exception.code, -32602)
        self.assertEqual(raised.exception.message, "invalid arguments")

    async def test_connect_is_idempotent(self):
        transport = FakeTransport(modern_server)
        client = McpClient(transport, "canvas")

        await client.connect()
        await client.connect()

        self.assertEqual(transport.methods(), ["server/discover"])

    async def test_unconnected_clients_refuse_requests(self):
        transport = FakeTransport(modern_server)
        client = McpClient(transport, "canvas")

        with self.assertRaises(RuntimeError) as raised:
            await client.call_tool("search", {})

        self.assertEqual(str(raised.exception), "mcp_client_not_connected")
        self.assertEqual(transport.calls, [])

    async def test_close_resets_the_session(self):
        transport = FakeTransport(modern_server)
        client = McpClient(transport, "canvas")
        await client.connect()

        await client.close()

        self.assertTrue(transport.closed)
        self.assertFalse(client.connected)
        self.assertEqual(client.tools, ())

    async def test_pagination_stops_at_the_page_limit(self):
        def endless(payload: dict) -> dict:
            if payload["method"] == "server/discover":
                return ok(payload, {"supportedVersions": ["2026-07-28"]})
            return ok(payload, {"tools": [], "nextCursor": "again"})

        transport = FakeTransport(endless)
        client = McpClient(transport, "canvas")
        await client.connect()

        with self.assertRaises(RuntimeError) as raised:
            await client.list_tools()

        self.assertEqual(str(raised.exception), "mcp_tools_pagination_limit")
        self.assertEqual(len(transport.calls), 21)


def legacy_server(payload: dict) -> dict:
    method = payload["method"]
    if method == "server/discover":
        return fail(payload, -32601, "method not found")
    if method == "initialize":
        return ok(
            payload,
            {
                "protocolVersion": "2025-06-18",
                "capabilities": {"tools": {}},
                "serverInfo": {"name": "old", "version": "0"},
            },
        )
    if method == "tools/list":
        return ok(
            payload,
            {"tools": [{"name": "ping_note", "description": "Ping a note.", "inputSchema": {}}]},
        )
    raise AssertionError(f"unexpected method {method}")


class LegacyFallbackTest(unittest.IsolatedAsyncioTestCase):
    async def test_discovery_failure_falls_back_to_initialize_without_meta(self):
        transport = FakeTransport(legacy_server)
        client = McpClient(transport, "legacy")

        await client.connect()

        self.assertTrue(client.legacy)
        self.assertEqual(client.protocol_version, "2025-06-18")
        self.assertEqual(transport.protocol_version, "2025-06-18")
        self.assertEqual(transport.methods(), ["server/discover", "initialize"])

        initialize = transport.calls[1]["payload"]["params"]
        self.assertEqual(initialize["protocolVersion"], "2025-06-18")
        self.assertEqual(initialize["capabilities"], {})
        self.assertEqual(initialize["clientInfo"]["name"], "right-hand-core-agent")
        self.assertNotIn("_meta", initialize)
        self.assertEqual(
            transport.notifications,
            [{"jsonrpc": "2.0", "method": "notifications/initialized"}],
        )

        tools = await client.list_tools()

        self.assertEqual([tool.name for tool in tools], ["ping_note"])
        self.assertNotIn("_meta", transport.calls[2]["payload"]["params"])

    async def test_unknown_versions_select_the_advertised_version_without_initialize(self):
        def server(payload: dict) -> dict:
            version = _meta_version(payload)
            if payload["method"] == "server/discover":
                if version == "2026-07-28":
                    return fail(
                        payload,
                        -32022,
                        "unsupported protocol version",
                        {"supportedVersions": ["2025-06-18"]},
                    )
                return ok(payload, {"supportedVersions": ["2025-06-18"]})
            if payload["method"] == "tools/list":
                return ok(payload, {"tools": []})
            raise AssertionError(f"unexpected method {payload['method']}")

        transport = FakeTransport(server)
        client = McpClient(transport, "old")

        await client.connect()
        await client.list_tools()

        self.assertFalse(client.legacy)
        self.assertEqual(client.protocol_version, "2025-06-18")
        self.assertEqual(transport.methods(), ["server/discover", "server/discover", "tools/list"])
        self.assertEqual(_meta_version(transport.calls[0]["payload"]), "2026-07-28")
        self.assertEqual(_meta_version(transport.calls[1]["payload"]), "2025-06-18")
        self.assertEqual(_meta_version(transport.calls[2]["payload"]), "2025-06-18")
        self.assertEqual(transport.notifications, [])

    async def test_no_mutually_supported_version_fails_fast(self):
        def server(payload: dict) -> dict:
            return fail(
                payload, -32022, "unsupported protocol version", {"supportedVersions": ["1999-01-01"]}
            )

        client = McpClient(FakeTransport(server), "future")

        with self.assertRaises(RuntimeError) as raised:
            await client.connect()

        self.assertEqual(str(raised.exception), "mcp_no_common_protocol_version")
        self.assertFalse(client.connected)
