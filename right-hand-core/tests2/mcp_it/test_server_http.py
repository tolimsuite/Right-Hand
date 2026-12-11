"""Behavior checks for POST /v1/mcp against a temporary memory directory."""

import unittest
import tempfile
from datetime import UTC, datetime
from pathlib import Path

from fastapi.testclient import TestClient

from config.settings import Settings
from entry import main
from write import atoms as memory_atoms
from write import scenes as memory_scenes
from write.atoms import MemoryAtom

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)
CLIENT_META = {
    "io.modelcontextprotocol/protocolVersion": "2026-07-28",
    "io.modelcontextprotocol/clientCapabilities": {},
}


def envelope(message_id, method, params=None):
    merged = dict(params or {})
    merged["_meta"] = dict(CLIENT_META)
    return {"jsonrpc": "2.0", "id": message_id, "method": method, "params": merged}


class McpEndpointTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        previous_settings = main._settings
        previous_store = main._memory_store
        main._settings = Settings(memory_dir=str(self.directory))
        main._memory_store = None
        self.store = main.memory_store()

        def restore():
            main._settings = previous_settings
            main._memory_store = previous_store

        self.addCleanup(restore)
        self.addCleanup(self.store.close)

    def client(self) -> TestClient:
        return TestClient(main.app)

    def test_discovery_and_tool_listing_are_exposed_as_json(self):
        with self.client() as client:
            discover = client.post("/v1/mcp", json=envelope(1, "server/discover"))
            listing = client.post("/v1/mcp", json=envelope(2, "tools/list"))

        self.assertEqual(discover.status_code, 200)
        self.assertEqual(discover.headers["content-type"], "application/json")
        self.assertEqual(discover.json()["result"]["supportedVersions"], ["2026-07-28"])
        self.assertEqual(
            discover.json()["result"]["_meta"]["io.modelcontextprotocol/serverInfo"]["name"],
            "right-hand-core",
        )
        tools = [item["name"] for item in listing.json()["result"]["tools"]]
        self.assertEqual(
            tools,
            [
                "knowledge_links",
                "knowledge_page",
                "knowledge_search",
                "memory_recall",
                "memory_scenes",
                "skills_list",
            ],
        )

    def test_knowledge_tools_follow_the_request_scope(self):
        with self.client() as client:
            client.post(
                "/v1/knowledge/pages",
                json={"path": "guides/setup", "content": "# Setup\n[[release notes]]"},
                headers={"X-Team-Id": "alpha"},
            )
            client.post(
                "/v1/knowledge/pages",
                json={"path": "release-notes", "content": "# Release Notes"},
                headers={"X-Team-Id": "alpha"},
            )
            scoped = client.post(
                "/v1/mcp",
                json=envelope(1, "tools/call", {"name": "knowledge_search", "arguments": {"query": "setup"}}),
                headers={"X-Team-Id": "alpha"},
            )
            hidden = client.post(
                "/v1/mcp",
                json=envelope(2, "tools/call", {"name": "knowledge_search", "arguments": {"query": "setup"}}),
                headers={"X-Team-Id": "beta"},
            )
            page = client.post(
                "/v1/mcp",
                json=envelope(3, "tools/call", {"name": "knowledge_page", "arguments": {"path": "guides/setup"}}),
                headers={"X-Team-Id": "alpha"},
            )
            links = client.post(
                "/v1/mcp",
                json=envelope(4, "tools/call", {"name": "knowledge_links", "arguments": {"path": "guides/setup"}}),
                headers={"X-Team-Id": "alpha"},
            )

        hits = scoped.json()["result"]["structuredContent"]["hits"]
        self.assertEqual([hit["path"] for hit in hits], ["guides/setup"])
        self.assertEqual(hidden.json()["result"]["structuredContent"]["hits"], [])
        self.assertIn("[[release notes]]", page.json()["result"]["structuredContent"]["content"])
        self.assertEqual(links.json()["result"]["structuredContent"]["outbound"], ["release-notes"])

    def test_missing_knowledge_pages_become_tool_errors(self):
        with self.client() as client:
            reply = client.post(
                "/v1/mcp",
                json=envelope(1, "tools/call", {"name": "knowledge_page", "arguments": {"path": "missing"}}),
            )

        self.assertEqual(reply.status_code, 200)
        result = reply.json()["result"]
        self.assertTrue(result["isError"])
        self.assertIn("missing", result["content"][0]["text"])

    def test_memory_tools_read_the_store(self):
        memory_atoms.put(
            MemoryAtom(
                atom_id="a-1",
                session_id="s1",
                kind="episodic",
                content="gradient brushes for posters",
                priority=72,
                scene_name="studio",
                source_message_ids=("src-a-1",),
                timestamps=(STAMP.isoformat(),),
                version=1,
                created_at=STAMP,
                updated_at=STAMP,
            ),
            store=self.store,
        )
        memory_scenes.rebuild_scenes("s1", now=STAMP, store=self.store)
        with self.client() as client:
            recall = client.post(
                "/v1/mcp",
                json=envelope(1, "tools/call", {"name": "memory_recall", "arguments": {"query": "gradient brushes"}}),
            )
            scenes = client.post(
                "/v1/mcp",
                json=envelope(2, "tools/call", {"name": "memory_scenes", "arguments": {"sessionId": "s1"}}),
            )

        hits = recall.json()["result"]["structuredContent"]["hits"]
        self.assertEqual([(hit["sessionId"], hit["id"]) for hit in hits], [("s1", "a-1")])
        self.assertGreater(recall.json()["result"]["structuredContent"]["topScore"], 0.0)
        scene = scenes.json()["result"]["structuredContent"]["scenes"][0]
        self.assertEqual(scene["path"], "scenes/studio.md")
        self.assertEqual(scene["atomVersions"], [{"atomId": "a-1", "version": 1}])

    def test_skill_listing_reads_the_installed_library(self):
        with self.client() as client:
            reply = client.post("/v1/mcp", json=envelope(1, "tools/call", {"name": "skills_list", "arguments": {}}))

        skills = reply.json()["result"]["structuredContent"]["skills"]
        self.assertIn("storyboard", [skill["name"] for skill in skills])
        self.assertTrue(all({"name", "version", "description"} <= set(skill) for skill in skills))

    def test_legacy_initialize_and_notifications_are_accepted(self):
        with self.client() as client:
            initialized = client.post(
                "/v1/mcp",
                json={
                    "jsonrpc": "2.0",
                    "id": 1,
                    "method": "initialize",
                    "params": {
                        "protocolVersion": "2025-06-18",
                        "capabilities": {},
                        "clientInfo": {"name": "old", "version": "0"},
                    },
                },
            )
            notified = client.post("/v1/mcp", json={"jsonrpc": "2.0", "method": "notifications/initialized"})

        self.assertEqual(initialized.status_code, 200)
        self.assertEqual(initialized.json()["result"]["protocolVersion"], "2025-06-18")
        self.assertEqual(notified.status_code, 202)
        self.assertEqual(notified.content, b"")

    def test_transport_failures_follow_the_protocol(self):
        with self.client() as client:
            unknown = client.post("/v1/mcp", json=envelope(1, "resources/list"))
            mismatched = client.post(
                "/v1/mcp", json=envelope(2, "tools/list"), headers={"MCP-Protocol-Version": "2025-06-18"}
            )
            broken = client.post("/v1/mcp", content=b"{not json", headers={"content-type": "application/json"})

        self.assertEqual(unknown.status_code, 404)
        self.assertEqual(unknown.json()["error"]["code"], -32601)
        self.assertEqual(mismatched.status_code, 400)
        self.assertEqual(mismatched.json()["error"]["code"], -32020)
        self.assertEqual(broken.status_code, 400)
        self.assertEqual(broken.json()["error"]["code"], -32700)
        self.assertEqual(broken.json()["id"], None)


if __name__ == "__main__":
    unittest.main()
