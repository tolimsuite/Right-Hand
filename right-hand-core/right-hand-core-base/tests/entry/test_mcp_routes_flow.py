"""End-to-end checks for the read-only MCP HTTP endpoint."""

import asyncio
import json
import tempfile
import unittest
from dataclasses import dataclass
from pathlib import Path
from unittest.mock import patch

import httpx
from fastapi import FastAPI
from fastapi.testclient import TestClient

from config.api import API_PREFIX
from config.settings import Settings
from entry.auth import INTERNAL_TOKEN_HEADER, install_internal_auth
from entry.mcp_routes import PROTOCOL_HEADER, create_mcp_router
from entry.platform_tools import PlatformHttpClientHolder
from knowledge.service import ingest
from write.persistence import MemoryStore, open_store

INTERNAL_TOKEN = "internal-secret"
MODERN_VERSION = "2026-07-28"
LEGACY_VERSION = "2025-06-18"
CANVAS_ID = "6f1b3c1e-8a16-4a7e-9f6b-1c2d3e4f5a6b"
READ_ONLY_TOOLS = (
    "knowledge_links",
    "knowledge_page",
    "knowledge_search",
    "memory_recall",
    "memory_scenes",
    "skills_list",
)
PLATFORM_TOOLS = ("canvas_get", "canvas_sync_status", "task_get")


@dataclass(frozen=True)
class Scope:
    team_id: str = "*"
    agent_id: str = "*"
    user_id: str = "*"


class McpRouteFlowTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)
        self.holder = PlatformHttpClientHolder(5.0)
        self.client = self.build_client(Settings(internal_token=INTERNAL_TOKEN))
        self.headers = {INTERNAL_TOKEN_HEADER: INTERNAL_TOKEN}

    def build_client(self, settings: Settings, scope: Scope | None = None) -> TestClient:
        app = FastAPI()
        install_internal_auth(app, settings)
        app.include_router(
            create_mcp_router(
                lambda: Scope() if scope is None else scope,
                lambda: self.store,
                lambda: None,
                lambda: settings,
                lambda: self.holder,
            )
        )
        client = TestClient(app)
        self.addCleanup(client.close)
        return client

    def exchange(self, message, *, protocol: str | None = None, headers: dict | None = None, raw: bytes | None = None):
        merged = dict(self.headers)
        if protocol is not None:
            merged[PROTOCOL_HEADER] = protocol
        if headers is not None:
            merged.update(headers)
        content = json.dumps(message).encode("utf-8") if raw is None else raw
        return self.client.post(API_PREFIX + "/mcp", content=content, headers=merged)

    def call_tool(self, name: str, arguments: dict | None = None):
        return self.exchange(
            {"jsonrpc": "2.0", "id": 7, "method": "tools/call", "params": {"name": name, "arguments": arguments or {}}}
        )


class HandshakeTest(McpRouteFlowTest):
    def test_initialize_returns_the_legacy_protocol_contract(self):
        response = self.exchange({"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {}})

        self.assertEqual(response.status_code, 200)
        result = response.json()["result"]
        self.assertEqual(result["protocolVersion"], LEGACY_VERSION)
        self.assertEqual(result["capabilities"], {"tools": {"listChanged": False}})
        self.assertEqual(result["serverInfo"], {"name": "right-hand-core", "version": "0.1.0"})

    def test_tools_list_exposes_only_read_only_tools(self):
        response = self.exchange({"jsonrpc": "2.0", "id": 2, "method": "tools/list", "params": {}})

        self.assertEqual(response.status_code, 200)
        tools = response.json()["result"]["tools"]
        self.assertEqual([tool["name"] for tool in tools], list(READ_ONLY_TOOLS))
        for tool in tools:
            self.assertEqual(tool["inputSchema"]["type"], "object")
            self.assertTrue(tool["description"])

    def test_tools_list_adds_platform_tools_when_the_control_plane_is_configured(self):
        client = self.build_client(
            Settings(internal_token=INTERNAL_TOKEN, request_base_url="http://platform.test")
        )
        response = client.post(
            API_PREFIX + "/mcp",
            content=json.dumps({"jsonrpc": "2.0", "id": 3, "method": "tools/list", "params": {}}).encode(),
            headers=self.headers,
        )

        names = [tool["name"] for tool in response.json()["result"]["tools"]]
        self.assertEqual(names, sorted(READ_ONLY_TOOLS + PLATFORM_TOOLS))

    def test_modern_tools_list_carries_cache_metadata(self):
        response = self.exchange(
            {
                "jsonrpc": "2.0",
                "id": 4,
                "method": "tools/list",
                "params": {
                    "_meta": {
                        "io.modelcontextprotocol/protocolVersion": MODERN_VERSION,
                        "io.modelcontextprotocol/clientCapabilities": {},
                    }
                },
            },
            protocol=MODERN_VERSION,
        )

        self.assertEqual(response.status_code, 200)
        result = response.json()["result"]
        self.assertEqual(result["resultType"], "complete")
        self.assertEqual(result["ttlMs"], 300000)
        self.assertEqual(result["cacheScope"], "public")


class ProtocolErrorTest(McpRouteFlowTest):
    def test_notification_is_acknowledged_without_a_body(self):
        response = self.exchange({"jsonrpc": "2.0", "method": "tools/list"})

        self.assertEqual(response.status_code, 202)
        self.assertEqual(response.content, b"")

    def test_malformed_json_returns_a_parse_error(self):
        response = self.exchange(None, raw=b"{not json")

        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["error"]["code"], -32700)

    def test_unknown_method_returns_not_found(self):
        response = self.exchange({"jsonrpc": "2.0", "id": 5, "method": "resources/list"})

        self.assertEqual(response.status_code, 404)
        self.assertEqual(response.json()["error"]["code"], -32601)

    def test_protocol_header_mismatch_is_rejected(self):
        response = self.exchange(
            {
                "jsonrpc": "2.0",
                "id": 6,
                "method": "tools/list",
                "params": {
                    "_meta": {
                        "io.modelcontextprotocol/protocolVersion": MODERN_VERSION,
                        "io.modelcontextprotocol/clientCapabilities": {},
                    }
                },
            },
            protocol=LEGACY_VERSION,
        )

        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["error"]["code"], -32020)

    def test_unknown_tool_returns_an_invalid_params_error(self):
        response = self.call_tool("canvas_delete")

        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["error"]["code"], -32602)
        self.assertEqual(response.json()["error"]["message"], "Unknown tool: canvas_delete")


class ToolCallTest(McpRouteFlowTest):
    def test_knowledge_search_returns_matching_pages(self):
        ingest(self.store, "notes/mood.md", "Warm gradient directions for poster work", title="Mood")

        response = self.call_tool("knowledge_search", {"query": "gradient"})

        self.assertEqual(response.status_code, 200)
        result = response.json()["result"]
        self.assertFalse(result["isError"])
        hits = result["structuredContent"]["hits"]
        self.assertEqual(hits[0]["path"], "notes/mood.md")
        self.assertEqual(hits[0]["title"], "Mood")
        self.assertEqual(json.loads(result["content"][0]["text"]), result["structuredContent"])

    def test_knowledge_search_applies_the_schema_default_and_scope(self):
        with patch("entry.mcp_tools.knowledge_service.search", return_value=[]) as search:
            response = self.call_tool("knowledge_search", {"query": "gradient"})

        self.assertEqual(response.status_code, 200)
        search.assert_called_once_with(self.store, "gradient", 5, team_id="*", agent_id="*", user_id="*")

    def test_knowledge_page_for_a_missing_path_is_a_tool_error(self):
        response = self.call_tool("knowledge_page", {"path": "notes/missing.md"})

        self.assertEqual(response.status_code, 200)
        result = response.json()["result"]
        self.assertTrue(result["isError"])
        self.assertEqual(result["content"][0]["text"], "knowledge page not found: notes/missing.md")

    def test_memory_recall_returns_scoped_message_hits(self):
        self.store.append("session-1", "warm gradient poster direction")

        response = self.call_tool("memory_recall", {"query": "gradient", "sessionId": "session-1"})

        result = response.json()["result"]
        self.assertFalse(result["isError"])
        hits = result["structuredContent"]["hits"]
        self.assertEqual(hits[0]["sessionId"], "session-1")
        self.assertEqual(hits[0]["kind"], "message")
        self.assertEqual(hits[0]["text"], "warm gradient poster direction")
        self.assertGreater(result["structuredContent"]["topScore"], 0.0)

    def test_memory_scenes_lists_nothing_for_an_unknown_session(self):
        response = self.call_tool("memory_scenes", {"sessionId": "session-404"})

        result = response.json()["result"]
        self.assertFalse(result["isError"])
        self.assertEqual(result["structuredContent"], {"scenes": []})

    def test_skills_list_reports_the_installed_versions(self):
        response = self.call_tool("skills_list")

        result = response.json()["result"]
        self.assertFalse(result["isError"])
        skills = {skill["name"]: skill["version"] for skill in result["structuredContent"]["skills"]}
        self.assertEqual(skills.get("storyboard"), 1)

    def test_missing_required_argument_is_a_tool_error(self):
        response = self.call_tool("knowledge_search")

        result = response.json()["result"]
        self.assertTrue(result["isError"])
        self.assertEqual(result["content"][0]["text"], "invalid arguments: 'query' is required")

    def test_unexpected_argument_is_a_tool_error(self):
        response = self.call_tool("knowledge_search", {"query": "gradient", "unexpected": 1})

        result = response.json()["result"]
        self.assertTrue(result["isError"])
        self.assertEqual(result["content"][0]["text"], "invalid arguments: unexpected 'unexpected'")


class PlatformToolTest(McpRouteFlowTest):
    def build_platform_client(self, scope: Scope) -> TestClient:
        return self.build_client(
            Settings(internal_token=INTERNAL_TOKEN, request_base_url="http://platform.test/"),
            scope,
        )

    def platform_client(self, handler) -> httpx.AsyncClient:
        client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
        self.addCleanup(asyncio.run, client.aclose())
        return client

    def test_canvas_get_reads_the_control_plane_and_forwards_the_caller_scope(self):
        client = self.build_platform_client(Scope("team-1", "agent-1", "user-1"))
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["url"] = str(request.url)
            seen["headers"] = dict(request.headers)
            return httpx.Response(200, json={"id": CANVAS_ID, "title": "Board"})

        with patch.object(self.holder, "get", return_value=self.platform_client(handler)):
            response = client.post(
                API_PREFIX + "/mcp",
                content=json.dumps(
                    {
                        "jsonrpc": "2.0",
                        "id": 8,
                        "method": "tools/call",
                        "params": {"name": "canvas_get", "arguments": {"canvasId": CANVAS_ID}},
                    }
                ).encode(),
                headers=self.headers,
            )

        result = response.json()["result"]
        self.assertFalse(result["isError"])
        self.assertEqual(result["structuredContent"], {"id": CANVAS_ID, "title": "Board"})
        self.assertEqual(
            seen["url"], f"http://platform.test{API_PREFIX}/canvases/{CANVAS_ID}"
        )
        self.assertEqual(seen["headers"]["x-team-id"], "team-1")
        self.assertEqual(seen["headers"]["x-agent-id"], "agent-1")
        self.assertEqual(seen["headers"]["x-user-id"], "user-1")

    def test_platform_requests_omit_unscoped_caller_headers(self):
        client = self.build_platform_client(Scope())
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["headers"] = dict(request.headers)
            return httpx.Response(200, json={"id": CANVAS_ID})

        with patch.object(self.holder, "get", return_value=self.platform_client(handler)):
            client.post(
                API_PREFIX + "/mcp",
                content=json.dumps(
                    {
                        "jsonrpc": "2.0",
                        "id": 9,
                        "method": "tools/call",
                        "params": {"name": "canvas_sync_status", "arguments": {"canvasId": CANVAS_ID}},
                    }
                ).encode(),
                headers=self.headers,
            )

        self.assertNotIn("x-team-id", seen["headers"])
        self.assertNotIn("x-agent-id", seen["headers"])
        self.assertNotIn("x-user-id", seen["headers"])

    def test_platform_missing_resource_becomes_a_tool_error(self):
        client = self.build_platform_client(Scope())

        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(404, json={"message": "not found"})

        with patch.object(self.holder, "get", return_value=self.platform_client(handler)):
            response = client.post(
                API_PREFIX + "/mcp",
                content=json.dumps(
                    {
                        "jsonrpc": "2.0",
                        "id": 10,
                        "method": "tools/call",
                        "params": {"name": "task_get", "arguments": {"taskId": CANVAS_ID}},
                    }
                ).encode(),
                headers=self.headers,
            )

        result = response.json()["result"]
        self.assertTrue(result["isError"])
        self.assertEqual(result["content"][0]["text"], "task not found")

    def test_platform_unexpected_status_becomes_a_tool_error(self):
        client = self.build_platform_client(Scope())

        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(503, text="unavailable")

        with patch.object(self.holder, "get", return_value=self.platform_client(handler)):
            response = client.post(
                API_PREFIX + "/mcp",
                content=json.dumps(
                    {
                        "jsonrpc": "2.0",
                        "id": 11,
                        "method": "tools/call",
                        "params": {"name": "canvas_get", "arguments": {"canvasId": CANVAS_ID}},
                    }
                ).encode(),
                headers=self.headers,
            )

        result = response.json()["result"]
        self.assertTrue(result["isError"])
        self.assertEqual(result["content"][0]["text"], "platform request failed: HTTP 503")

    def test_invalid_task_identifier_is_a_tool_error(self):
        client = self.build_platform_client(Scope())

        def handler(request: httpx.Request) -> httpx.Response:
            raise AssertionError("an invalid identifier must not reach the control plane")

        with patch.object(self.holder, "get", return_value=self.platform_client(handler)):
            response = client.post(
                API_PREFIX + "/mcp",
                content=json.dumps(
                    {
                        "jsonrpc": "2.0",
                        "id": 12,
                        "method": "tools/call",
                        "params": {"name": "task_get", "arguments": {"taskId": "not-a-uuid"}},
                    }
                ).encode(),
                headers=self.headers,
            )

        result = response.json()["result"]
        self.assertTrue(result["isError"])
        self.assertEqual(result["content"][0]["text"], "invalid arguments: 'taskId' must be a UUID")


class AuthenticationTest(McpRouteFlowTest):
    def test_missing_internal_token_is_rejected(self):
        response = self.client.post(
            API_PREFIX + "/mcp",
            content=json.dumps({"jsonrpc": "2.0", "id": 13, "method": "tools/list"}).encode(),
        )

        self.assertEqual(response.status_code, 401)
        self.assertEqual(response.json(), {"code": "UNAUTHENTICATED", "message": "internal token required"})

    def test_configured_internal_token_is_accepted(self):
        response = self.exchange({"jsonrpc": "2.0", "id": 14, "method": "tools/list"})

        self.assertEqual(response.status_code, 200)


if __name__ == "__main__":
    unittest.main()
