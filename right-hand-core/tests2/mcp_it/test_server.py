"""Behavior checks for the server-side MCP handler: envelopes, negotiation, pagination, and tool calls."""

import json
import unittest

from mcp.client import McpClient
from mcp.server import McpServer, ServerTool, ToolExecutionError, parse_error_reply
from mcp_it.fakes import FakeTransport

PROTOCOL_VERSION = "2026-07-28"
CLIENT_META = {
    "io.modelcontextprotocol/protocolVersion": PROTOCOL_VERSION,
    "io.modelcontextprotocol/clientCapabilities": {},
    "io.modelcontextprotocol/clientInfo": {"name": "tests", "version": "0"},
}
QUERY_SCHEMA = {
    "type": "object",
    "properties": {
        "query": {"type": "string", "minLength": 1},
        "topK": {"type": "integer", "minimum": 1, "maximum": 10, "default": 5},
    },
    "required": ["query"],
    "additionalProperties": False,
}


def modern(message_id, method, params=None, *, meta=None):
    merged = dict(params or {})
    merged["_meta"] = dict(CLIENT_META if meta is None else meta)
    return {"jsonrpc": "2.0", "id": message_id, "method": method, "params": merged}


def echo_handler(arguments):
    return {"echo": dict(arguments)}


def failing_handler(arguments):
    raise ToolExecutionError("the requested page does not exist")


def exploding_handler(arguments):
    raise RuntimeError("secret detail")


def tool(name, handler=echo_handler, schema=None):
    return ServerTool(
        name=name,
        description=f"{name} description",
        input_schema=dict(QUERY_SCHEMA if schema is None else schema),
        handler=handler,
    )


class DispatchTest(unittest.TestCase):
    def setUp(self):
        self.server = McpServer((tool("search"), tool("read")))

    def test_discover_reports_versions_capabilities_and_server_info(self):
        reply = self.server.handle(modern(1, "server/discover"))

        result = reply.body["result"]
        self.assertEqual(reply.status_code, 200)
        self.assertEqual(result["resultType"], "complete")
        self.assertEqual(result["supportedVersions"], ["2026-07-28"])
        self.assertIn("tools", result["capabilities"])
        self.assertGreaterEqual(result["ttlMs"], 0)
        self.assertEqual(result["cacheScope"], "public")
        self.assertEqual(result["_meta"]["io.modelcontextprotocol/serverInfo"]["name"], "right-hand-core")

    def test_unsupported_versions_are_rejected_with_the_supported_list(self):
        meta = {**CLIENT_META, "io.modelcontextprotocol/protocolVersion": "1999-01-01"}

        reply = self.server.handle(modern(2, "server/discover", meta=meta))

        self.assertEqual(reply.status_code, 400)
        self.assertEqual(reply.body["error"]["code"], -32022)
        self.assertEqual(
            reply.body["error"]["data"],
            {"supported": ["2026-07-28"], "requested": "1999-01-01"},
        )

    def test_modern_requests_require_protocol_metadata(self):
        empty = self.server.handle(modern(3, "tools/list", meta={}))
        no_capabilities = self.server.handle(
            modern(4, "tools/list", meta={"io.modelcontextprotocol/protocolVersion": PROTOCOL_VERSION})
        )

        self.assertEqual(empty.status_code, 400)
        self.assertEqual(empty.body["error"]["code"], -32602)
        self.assertIn("protocolVersion", empty.body["error"]["message"])
        self.assertEqual(no_capabilities.body["error"]["code"], -32602)
        self.assertIn("clientCapabilities", no_capabilities.body["error"]["message"])

    def test_protocol_header_must_match_the_body(self):
        reply = self.server.handle(modern(5, "tools/list"), protocol_header="2025-06-18")

        self.assertEqual(reply.status_code, 400)
        self.assertEqual(reply.body["error"]["code"], -32020)
        self.assertIn("2025-06-18", reply.body["error"]["message"])

    def test_unknown_methods_map_to_method_not_found(self):
        reply = self.server.handle(modern(6, "resources/list"))

        self.assertEqual(reply.status_code, 404)
        self.assertEqual(reply.body["error"]["code"], -32601)
        self.assertIn("resources/list", reply.body["error"]["message"])

    def test_notifications_produce_no_response_body(self):
        reply = self.server.handle({"jsonrpc": "2.0", "method": "notifications/initialized"})

        self.assertEqual(reply.status_code, 202)
        self.assertIsNone(reply.body)

    def test_ping_answers_with_a_complete_result_in_modern_mode(self):
        reply = self.server.handle(modern(7, "ping"))

        self.assertEqual(reply.status_code, 200)
        self.assertEqual(reply.body["result"]["resultType"], "complete")
        self.assertIn("io.modelcontextprotocol/serverInfo", reply.body["result"]["_meta"])

    def test_malformed_envelopes_are_invalid_requests(self):
        for message in (
            [],
            "not-a-message",
            {"jsonrpc": "1.0", "id": 1, "method": "ping"},
            {"jsonrpc": "2.0", "id": None, "method": "ping"},
            {"jsonrpc": "2.0", "id": True, "method": "ping"},
            {"jsonrpc": "2.0", "id": 1},
        ):
            reply = self.server.handle(message)
            self.assertEqual(reply.body["error"]["code"], -32600, message)
            self.assertEqual(reply.status_code, 400, message)

        bad_params = self.server.handle({"jsonrpc": "2.0", "id": 8, "method": "tools/list", "params": []})

        self.assertEqual(bad_params.body["error"]["code"], -32602)

    def test_parse_errors_use_the_json_rpc_code(self):
        reply = parse_error_reply()

        self.assertEqual(reply.status_code, 400)
        self.assertIsNone(reply.body["id"])
        self.assertEqual(reply.body["error"]["code"], -32700)


class LegacyFallbackTest(unittest.TestCase):
    def setUp(self):
        self.server = McpServer((tool("search"),))

    def initialize(self, version):
        request = {
            "jsonrpc": "2.0",
            "id": 1,
            "method": "initialize",
            "params": {"protocolVersion": version, "capabilities": {}, "clientInfo": {"name": "old", "version": "0"}},
        }
        return self.server.handle(request)

    def test_initialize_answers_the_legacy_shape_without_modern_fields(self):
        reply = self.initialize("2025-06-18")

        result = reply.body["result"]
        self.assertEqual(reply.status_code, 200)
        self.assertEqual(result["protocolVersion"], "2025-06-18")
        self.assertEqual(result["capabilities"], {"tools": {"listChanged": False}})
        self.assertEqual(result["serverInfo"]["name"], "right-hand-core")
        self.assertNotIn("resultType", result)
        self.assertNotIn("_meta", result)

    def test_unknown_initialize_versions_fall_back_to_the_legacy_version(self):
        reply = self.initialize("1999-01-01")

        self.assertEqual(reply.body["result"]["protocolVersion"], "2025-06-18")

    def test_legacy_tools_list_and_call_omit_modern_fields(self):
        listing = self.server.handle({"jsonrpc": "2.0", "id": 2, "method": "tools/list"})
        call = self.server.handle(
            {
                "jsonrpc": "2.0",
                "id": 3,
                "method": "tools/call",
                "params": {"name": "search", "arguments": {"query": "harbour"}},
            }
        )

        self.assertEqual([tool["name"] for tool in listing.body["result"]["tools"]], ["search"])
        self.assertNotIn("resultType", listing.body["result"])
        self.assertNotIn("_meta", listing.body["result"])
        self.assertNotIn("resultType", call.body["result"])
        self.assertFalse(call.body["result"]["isError"])

    def test_legacy_execution_errors_stay_in_the_result(self):
        server = McpServer((tool("fail", handler=failing_handler),))

        reply = server.handle(
            {"jsonrpc": "2.0", "id": 4, "method": "tools/call", "params": {"name": "fail", "arguments": {"query": "x"}}}
        )

        self.assertTrue(reply.body["result"]["isError"])
        self.assertNotIn("resultType", reply.body["result"])


class AsyncHandlerTest(unittest.IsolatedAsyncioTestCase):
    async def test_handle_async_awaits_async_and_sync_handlers(self):
        async def echo(arguments):
            return {"echo": dict(arguments)}

        server = McpServer((tool("async_tool", handler=echo), tool("sync_tool")))

        async_reply = await server.handle_async(
            modern(1, "tools/call", {"name": "async_tool", "arguments": {"query": "harbour"}})
        )
        sync_reply = await server.handle_async(
            modern(2, "tools/call", {"name": "sync_tool", "arguments": {"query": "harbour"}})
        )

        self.assertFalse(async_reply.body["result"]["isError"])
        self.assertEqual(async_reply.body["result"]["structuredContent"], {"echo": {"query": "harbour", "topK": 5}})
        self.assertEqual(sync_reply.body["result"]["structuredContent"]["echo"]["query"], "harbour")

    async def test_async_handler_errors_become_is_error_results(self):
        async def failing(arguments):
            raise ToolExecutionError("control plane unavailable")

        server = McpServer((tool("failing", handler=failing),))

        reply = await server.handle_async(
            modern(1, "tools/call", {"name": "failing", "arguments": {"query": "x"}})
        )

        self.assertTrue(reply.body["result"]["isError"])
        self.assertEqual(reply.body["result"]["content"], [{"type": "text", "text": "control plane unavailable"}])

    def test_sync_handle_rejects_async_handlers(self):
        async def echo(arguments):
            return {"echo": dict(arguments)}

        server = McpServer((tool("async_tool", handler=echo),))

        with self.assertRaises(RuntimeError) as raised:
            server.handle(modern(1, "tools/call", {"name": "async_tool", "arguments": {"query": "x"}}))

        self.assertIn("async_tool", str(raised.exception))


class ToolListTest(unittest.TestCase):
    def test_tool_pages_are_sorted_and_cursored(self):
        server = McpServer((tool("c"), tool("a"), tool("b")), page_size=2)

        first = server.handle(modern(1, "tools/list"))
        second = server.handle(modern(2, "tools/list", {"cursor": first.body["result"]["nextCursor"]}))

        self.assertEqual([item["name"] for item in first.body["result"]["tools"]], ["a", "b"])
        self.assertEqual(first.body["result"]["nextCursor"], "2")
        self.assertIn("inputSchema", first.body["result"]["tools"][0])
        self.assertEqual([item["name"] for item in second.body["result"]["tools"]], ["c"])
        self.assertNotIn("nextCursor", second.body["result"])

    def test_tool_listing_carries_cache_hints(self):
        server = McpServer((tool("a"),))

        result = server.handle(modern(1, "tools/list")).body["result"]

        self.assertEqual(result["resultType"], "complete")
        self.assertGreaterEqual(result["ttlMs"], 0)
        self.assertEqual(result["cacheScope"], "public")

    def test_invalid_cursors_are_invalid_params(self):
        server = McpServer((tool("a"),), page_size=1)

        for cursor in ("nope", "5", 7):
            reply = server.handle(modern(1, "tools/list", {"cursor": cursor}))
            self.assertEqual(reply.body["error"]["code"], -32602, cursor)

    def test_duplicate_tool_names_are_rejected(self):
        with self.assertRaises(ValueError) as raised:
            McpServer((tool("a"), tool("a")))

        self.assertEqual(str(raised.exception), "mcp_duplicate_tool_name")

    def test_unsupported_schema_properties_are_rejected(self):
        with self.assertRaises(ValueError):
            tool("bad", schema={"type": "object", "properties": {"query": {"type": "number"}}})
        with self.assertRaises(ValueError):
            tool("bad", schema={"type": "object", "required": ["missing"], "properties": {}})
        with self.assertRaises(ValueError):
            tool(
                "bad",
                schema={"type": "object", "properties": {"topK": {"type": "integer", "default": "five"}}},
            )


class ToolCallTest(unittest.TestCase):
    def setUp(self):
        self.calls = []

        def capture(arguments):
            self.calls.append(dict(arguments))
            return {"ok": True}

        self.server = McpServer(
            (
                ServerTool(name="search", description="Search.", input_schema=dict(QUERY_SCHEMA), handler=capture),
                ServerTool(name="fail", description="Fail.", input_schema=dict(QUERY_SCHEMA), handler=failing_handler),
                ServerTool(
                    name="explode", description="Explode.", input_schema=dict(QUERY_SCHEMA), handler=exploding_handler
                ),
            )
        )

    def call(self, name, arguments, message_id=1):
        return self.server.handle(modern(message_id, "tools/call", {"name": name, "arguments": arguments}))

    def test_successful_calls_return_text_and_structured_content(self):
        reply = self.call("search", {"query": "harbour"})

        result = reply.body["result"]
        self.assertEqual(reply.status_code, 200)
        self.assertEqual(result["resultType"], "complete")
        self.assertFalse(result["isError"])
        self.assertEqual(result["structuredContent"], {"ok": True})
        self.assertEqual(json.loads(result["content"][0]["text"]), {"ok": True})
        self.assertEqual(self.calls, [{"query": "harbour", "topK": 5}])

    def test_argument_validation_reports_tool_execution_errors(self):
        checks = (
            (self.call("search", {}), "'query'"),
            (self.call("search", {"query": "x", "topK": 0}), "'topK'"),
            (self.call("search", {"query": "x", "topK": True}), "'topK'"),
            (self.call("search", {"query": "x", "extra": 1}), "extra"),
        )

        for reply, fragment in checks:
            result = reply.body["result"]
            self.assertTrue(result["isError"], fragment)
            self.assertIn(fragment, result["content"][0]["text"])
            self.assertNotIn("structuredContent", result)
        self.assertEqual(self.calls, [])

    def test_unknown_tools_are_protocol_errors(self):
        reply = self.call("missing", {"query": "x"})

        self.assertEqual(reply.status_code, 400)
        self.assertEqual(reply.body["error"]["code"], -32602)
        self.assertIn("missing", reply.body["error"]["message"])

    def test_malformed_call_params_are_protocol_errors(self):
        unnamed = self.server.handle(modern(1, "tools/call", {"arguments": {}}))
        bad_arguments = self.server.handle(modern(2, "tools/call", {"name": "search", "arguments": []}))

        self.assertEqual(unnamed.body["error"]["code"], -32602)
        self.assertEqual(bad_arguments.body["error"]["code"], -32602)

    def test_tool_execution_errors_become_is_error_results(self):
        reply = self.call("fail", {"query": "x"})

        result = reply.body["result"]
        self.assertTrue(result["isError"])
        self.assertEqual(result["content"], [{"type": "text", "text": "the requested page does not exist"}])

    def test_unexpected_failures_map_to_internal_errors_without_details(self):
        with self.assertLogs("mcp.server", level="ERROR") as captured:
            reply = self.call("explode", {"query": "x"})

        self.assertEqual(reply.status_code, 500)
        self.assertEqual(reply.body["error"]["code"], -32603)
        self.assertEqual(reply.body["error"]["message"], "Internal error")
        self.assertNotIn("secret detail", json.dumps(reply.body))
        self.assertTrue(any("explode" in line for line in captured.output))


class ClientServerLoopTest(unittest.IsolatedAsyncioTestCase):
    async def test_the_agent_client_negotiates_and_calls_the_handler(self):
        server = McpServer((tool("search"),))
        transport = FakeTransport(lambda payload: server.handle(payload).body)

        client = McpClient(transport, "right-hand-core")
        await client.connect()
        tools = await client.list_tools()
        result = await client.call_tool("search", {"query": "harbour"})

        self.assertFalse(client.legacy)
        self.assertEqual(client.protocol_version, "2026-07-28")
        self.assertEqual([item.name for item in tools], ["search"])
        self.assertEqual(result.structured_content["echo"], {"query": "harbour", "topK": 5})
        self.assertFalse(result.is_error)


if __name__ == "__main__":
    unittest.main()
