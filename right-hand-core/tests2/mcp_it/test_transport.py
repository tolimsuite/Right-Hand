"""Behavior checks for the stdio and streamable HTTP transports."""

import asyncio
import json
import sys
import unittest

import httpx

from mcp.client import McpClient
from mcp.jsonrpc import request
from mcp.transport import StreamableHttpTransport, StdioTransport

FAKE_SERVER = r"""
import json
import sys


def send(message):
    sys.stdout.write(json.dumps(message) + "\n")
    sys.stdout.flush()


print("fake mcp server ready", file=sys.stderr, flush=True)

for line in sys.stdin:
    line = line.strip()
    if not line:
        continue
    message = json.loads(line)
    method = message.get("method")
    message_id = message.get("id")
    if message_id is None:
        continue
    if method == "server/discover":
        send({"jsonrpc": "2.0", "id": message_id, "result": {"supportedVersions": ["2026-07-28"]}})
    elif method == "tools/list":
        send({"jsonrpc": "2.0", "method": "notifications/message", "params": {"level": "info"}})
        send(
            {
                "jsonrpc": "2.0",
                "id": message_id,
                "result": {
                    "tools": [
                        {"name": "echo", "description": "Echo text.", "inputSchema": {"type": "object"}}
                    ]
                },
            }
        )
    elif method == "tools/call":
        send({"jsonrpc": "2.0", "id": 9001, "method": "ping"})
        for reply in sys.stdin:
            reply = reply.strip()
            if not reply:
                continue
            if json.loads(reply).get("id") == 9001:
                break
        arguments = (message.get("params") or {}).get("arguments") or {}
        send(
            {
                "jsonrpc": "2.0",
                "id": message_id,
                "result": {"content": [{"type": "text", "text": "echo " + str(arguments.get("text", ""))}]},
            }
        )
    else:
        send({"jsonrpc": "2.0", "id": message_id, "error": {"code": -32601, "message": "method not found"}})
"""

SILENT_SERVER = "import sys\nfor _line in sys.stdin:\n    pass\n"


class StdioTransportTest(unittest.IsolatedAsyncioTestCase):
    async def test_roundtrip_skips_notifications_answers_ping_and_ignores_stderr(self):
        await asyncio.wait_for(self._roundtrip(), timeout=10)

    async def _roundtrip(self) -> None:
        transport = StdioTransport([sys.executable, "-u", "-c", FAKE_SERVER], request_timeout=5)
        client = McpClient(transport, "fake")
        try:
            await client.connect()
            self.assertFalse(client.legacy)
            self.assertEqual(client.protocol_version, "2026-07-28")

            tools = await client.list_tools()
            self.assertEqual([tool.name for tool in tools], ["echo"])

            result = await client.call_tool("echo", {"text": "harbour"})
            self.assertEqual(result.content, [{"type": "text", "text": "echo harbour"}])
            self.assertFalse(result.is_error)

            payload = {"jsonrpc": "2.0", "id": 77, "method": "tools/list", "params": {}}
            reply = await transport.request(payload, method="tools/list")
            self.assertEqual(reply["id"], 77)
            self.assertEqual(reply["result"]["tools"][0]["name"], "echo")
        finally:
            await client.close()

    async def test_request_timeout_surfaces_as_timeout_error(self):
        await asyncio.wait_for(self._timeout_case(), timeout=10)

    async def _timeout_case(self) -> None:
        transport = StdioTransport([sys.executable, "-u", "-c", SILENT_SERVER], request_timeout=0.2)
        try:
            with self.assertRaises(TimeoutError) as raised:
                await transport.request(
                    {"jsonrpc": "2.0", "id": 1, "method": "ping", "params": {}}, method="ping"
                )
            self.assertEqual(str(raised.exception), "mcp_stdio_timeout")
        finally:
            await transport.close()

    async def test_empty_commands_and_use_after_close_are_rejected(self):
        with self.assertRaises(ValueError) as raised:
            StdioTransport([])
        self.assertEqual(str(raised.exception), "mcp_stdio_requires_command")

        transport = StdioTransport([sys.executable, "-u", "-c", SILENT_SERVER])
        await transport.close()
        with self.assertRaises(RuntimeError) as closed:
            await transport.notify({"jsonrpc": "2.0", "method": "notifications/initialized"})
        self.assertEqual(str(closed.exception), "mcp_stdio_closed")


def _ok_response(payload: dict) -> dict:
    return {"jsonrpc": "2.0", "id": payload["id"], "result": {"tools": []}}


class StreamableHttpTransportTest(unittest.IsolatedAsyncioTestCase):
    def _transport(self, handler) -> StreamableHttpTransport:
        transport = StreamableHttpTransport(
            "https://mcp.example/rpc",
            headers={"Authorization": "Bearer token"},
            request_timeout=2,
            http_transport=httpx.MockTransport(handler),
        )
        self.addAsyncCleanup(transport.close)
        return transport

    async def test_tool_calls_post_protocol_headers_and_the_message(self):
        seen: list[httpx.Request] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen.append(request)
            return httpx.Response(200, json=_ok_response(json.loads(request.content)))

        transport = self._transport(handler)
        payload = request(
            5,
            "tools/call",
            {"name": "echo", "arguments": {}},
            modern=True,
            protocol_version="2026-07-28",
        )

        reply = await transport.request(payload, method="tools/call", tool_name="echo")

        self.assertEqual(reply["result"], {"tools": []})
        sent = seen[0]
        self.assertEqual(str(sent.url), "https://mcp.example/rpc")
        self.assertEqual(sent.headers["content-type"], "application/json")
        self.assertEqual(sent.headers["accept"], "application/json, text/event-stream")
        self.assertEqual(sent.headers["mcp-protocol-version"], "2026-07-28")
        self.assertEqual(sent.headers["mcp-method"], "tools/call")
        self.assertEqual(sent.headers["mcp-name"], "echo")
        self.assertEqual(sent.headers["authorization"], "Bearer token")
        self.assertEqual(json.loads(sent.content), payload)

    async def test_non_tool_requests_omit_the_name_header_and_use_legacy_version(self):
        seen: list[httpx.Request] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen.append(request)
            return httpx.Response(200, json=_ok_response(json.loads(request.content)))

        transport = self._transport(handler)
        transport.protocol_version = "2025-06-18"
        payload = request(6, "tools/list", {}, modern=False)

        await transport.request(payload, method="tools/list")

        self.assertNotIn("mcp-name", seen[0].headers)
        self.assertEqual(seen[0].headers["mcp-protocol-version"], "2025-06-18")

    async def test_sse_responses_are_correlated_by_id(self):
        body = (
            'event: message\ndata: {"jsonrpc": "2.0", "method": "notifications/message", "params": {}}\n\n'
            'event: message\ndata: {"jsonrpc": "2.0", "id": 9, "result": {"tools": [{"name": "x"}]}}\n\n'
        )

        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200, text=body, headers={"content-type": "text/event-stream"}
            )

        transport = self._transport(handler)
        payload = request(9, "tools/list", {}, modern=True)

        reply = await transport.request(payload, method="tools/list")

        self.assertEqual(reply["result"], {"tools": [{"name": "x"}]})

    async def test_session_ids_are_echoed_on_followup_requests(self):
        seen: list[httpx.Request] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen.append(request)
            headers = {"Mcp-Session-Id": "session-1"} if len(seen) == 1 else {}
            return httpx.Response(
                200, json=_ok_response(json.loads(request.content)), headers=headers
            )

        transport = self._transport(handler)

        await transport.request(request(1, "tools/list", {}, modern=True), method="tools/list")
        await transport.request(request(2, "tools/list", {}, modern=True), method="tools/list")

        self.assertNotIn("mcp-session-id", seen[0].headers)
        self.assertEqual(seen[1].headers["mcp-session-id"], "session-1")

    async def test_notifications_accept_an_empty_202_response(self):
        seen: list[httpx.Request] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen.append(request)
            return httpx.Response(202)

        transport = self._transport(handler)
        notification = {"jsonrpc": "2.0", "method": "notifications/initialized"}

        await transport.notify(notification)

        self.assertEqual(json.loads(seen[0].content), notification)
        self.assertEqual(seen[0].headers["mcp-method"], "notifications/initialized")

    async def test_json_rpc_errors_come_back_as_bodies(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={
                    "jsonrpc": "2.0",
                    "id": 2,
                    "error": {"code": -32601, "message": "nope"},
                },
            )

        transport = self._transport(handler)
        payload = request(2, "tools/list", {}, modern=True)

        reply = await transport.request(payload, method="tools/list")

        self.assertEqual(reply["error"]["code"], -32601)

    async def test_http_status_and_non_json_successes_are_rejected(self):
        def failing(request: httpx.Request) -> httpx.Response:
            return httpx.Response(500, text="server exploded")

        transport = self._transport(failing)
        with self.assertRaises(httpx.HTTPStatusError):
            await transport.request(request(3, "tools/list", {}, modern=True), method="tools/list")

        def plain(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, text="ok", headers={"content-type": "text/plain"})

        plain_transport = self._transport(plain)
        with self.assertRaises(RuntimeError) as raised:
            await plain_transport.request(
                request(4, "tools/list", {}, modern=True), method="tools/list"
            )
        self.assertIn("mcp_http_invalid_response", str(raised.exception))

    async def test_sse_response_missing_the_matching_id_is_rejected(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                text='data: {"jsonrpc": "2.0", "id": 99, "result": {}}\n\n',
                headers={"content-type": "text/event-stream"},
            )

        transport = self._transport(handler)
        with self.assertRaises(RuntimeError) as raised:
            await transport.request(request(5, "tools/list", {}, modern=True), method="tools/list")

        self.assertEqual(str(raised.exception), "mcp_http_missing_response")

    async def test_blank_urls_are_rejected(self):
        with self.assertRaises(ValueError) as raised:
            StreamableHttpTransport("  ")
        self.assertEqual(str(raised.exception), "mcp_http_requires_url")
