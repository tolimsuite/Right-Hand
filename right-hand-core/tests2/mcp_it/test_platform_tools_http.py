"""Behavior checks for the control-plane tools on POST /v1/mcp against a temporary memory directory."""

import json
import tempfile
import unittest
import uuid
from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient

from config.settings import Settings
from entry import main
from mcp_it.platform_fakes import FakePlatformHttp

CANVAS_ID = uuid.UUID("1e2b3c4d-0000-4000-8000-000000000001")
BASE_URL = "http://control-plane:8080"
CLIENT_META = {
    "io.modelcontextprotocol/protocolVersion": "2026-07-28",
    "io.modelcontextprotocol/clientCapabilities": {},
}


def envelope(message_id, method, params=None):
    merged = dict(params or {})
    merged["_meta"] = dict(CLIENT_META)
    return {"jsonrpc": "2.0", "id": message_id, "method": method, "params": merged}


class PlatformToolsEndpointTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        previous_settings = main._settings
        previous_store = main._memory_store
        main._settings = Settings(memory_dir=str(self.directory))
        main._memory_store = None
        store = main.memory_store()

        def restore():
            main._settings = previous_settings
            main._memory_store = previous_store

        self.addCleanup(restore)
        self.addCleanup(store.close)

    def configure_control_plane(self) -> None:
        main._settings = Settings(memory_dir=str(self.directory), request_base_url=BASE_URL)

    def test_platform_tools_are_listed_only_when_the_control_plane_is_configured(self):
        with TestClient(main.app) as client:
            absent = client.post("/v1/mcp", json=envelope(1, "tools/list"))
            self.configure_control_plane()
            present = client.post("/v1/mcp", json=envelope(2, "tools/list"))

        absent_tools = {item["name"] for item in absent.json()["result"]["tools"]}
        present_tools = {item["name"] for item in present.json()["result"]["tools"]}
        self.assertFalse({"canvas_get", "task_get", "canvas_sync_status"} & absent_tools)
        self.assertTrue({"canvas_get", "task_get", "canvas_sync_status"} <= present_tools)
        self.assertIn("knowledge_search", present_tools)

    def test_canvas_get_returns_the_normalized_control_plane_document(self):
        self.configure_control_plane()
        document = {"id": str(CANVAS_ID), "title": "Storyboard", "canvasVersion": 4}
        fake = FakePlatformHttp(body=json.dumps(document).encode())
        with TestClient(main.app) as client:
            with patch("httpx.AsyncClient", fake):
                reply = client.post(
                    "/v1/mcp",
                    json=envelope(1, "tools/call",
                                  {"name": "canvas_get", "arguments": {"canvasId": str(CANVAS_ID)}}),
                    headers={"X-Team-Id": "alpha"},
                )

        result = reply.json()["result"]
        self.assertFalse(result["isError"])
        self.assertEqual(result["structuredContent"], document)
        self.assertEqual(json.loads(result["content"][0]["text"]), document)
        self.assertEqual(fake.requests[0]["url"], f"{BASE_URL}/v1/canvases/{CANVAS_ID}")
        self.assertEqual(fake.requests[0]["headers"], {"X-Team-Id": "alpha"})

    def test_control_plane_failures_become_tool_errors_without_upstream_bodies(self):
        self.configure_control_plane()
        fake = FakePlatformHttp(status_code=500, body=b'{"error":"internal host detail"}')
        with TestClient(main.app) as client:
            with patch("httpx.AsyncClient", fake):
                reply = client.post(
                    "/v1/mcp",
                    json=envelope(1, "tools/call",
                                  {"name": "task_get", "arguments": {"taskId": str(uuid.uuid4())}}),
                )

        result = reply.json()["result"]
        self.assertTrue(result["isError"])
        self.assertEqual(result["content"], [{"type": "text", "text": "platform request failed: HTTP 500"}])


if __name__ == "__main__":
    unittest.main()
