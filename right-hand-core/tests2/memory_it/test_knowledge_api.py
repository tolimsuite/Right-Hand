"""Behavior checks for the /v1/knowledge HTTP API against a temporary memory directory."""

import tempfile
import unittest
from pathlib import Path

from fastapi.testclient import TestClient

from config.settings import Settings
from entry import main


class KnowledgeApiTest(unittest.TestCase):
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

    def ingest(self, client: TestClient, path: str, content: str, *, title: str | None = None):
        payload = {"path": path, "content": content}
        if title is not None:
            payload["title"] = title
        return client.post("/v1/knowledge/pages", json=payload)

    def test_ingest_returns_created_page_with_location_and_no_envelope(self):
        with self.client() as client:
            response = self.ingest(client, "Guides/Setup", "# Setup\nSee [[Release Notes]].")

        body = response.json()
        self.assertEqual(response.status_code, 201)
        self.assertEqual(response.headers["location"], "/v1/knowledge/pages/guides/setup")
        self.assertEqual(body["path"], "guides/setup")
        self.assertEqual(body["title"], "Setup")
        self.assertEqual(body["content"], "# Setup\nSee [[Release Notes]].")
        self.assertEqual(body["revision"], 1)
        self.assertIn("updatedAt", body)
        self.assertNotIn("data", body)

    def test_reingest_updates_the_revision_and_links(self):
        with self.client() as client:
            self.ingest(client, "setup", "# Setup\n[[old target]]")
            updated = self.ingest(client, "setup", "# Setup\n[[release notes]]")
            links = client.get("/v1/knowledge/pages/setup/links")

        self.assertEqual(updated.status_code, 201)
        self.assertEqual(updated.json()["revision"], 2)
        self.assertEqual(links.json(), {"path": "setup", "outbound": ["release-notes"], "inbound": []})

    def test_links_include_inbound_sources(self):
        with self.client() as client:
            self.ingest(client, "release-notes", "# Release Notes")
            self.ingest(client, "setup", "# Setup\n[[release-notes]]")
            links = client.get("/v1/knowledge/pages/release-notes/links")

        self.assertEqual(links.json()["inbound"], ["setup"])
        self.assertEqual(links.json()["outbound"], [])

    def test_listing_is_paginated_in_path_order(self):
        with self.client() as client:
            for path in ("c", "a", "b"):
                self.ingest(client, path, f"# {path}")
            first = client.get("/v1/knowledge/pages", params={"page": 1, "size": 2})
            second = client.get("/v1/knowledge/pages", params={"page": 2, "size": 2})

        body = first.json()
        self.assertEqual([item["path"] for item in body["items"]], ["a", "b"])
        self.assertEqual((body["page"], body["size"], body["total"]), (1, 2, 3))
        self.assertEqual([item["path"] for item in second.json()["items"]], ["c"])
        self.assertEqual(second.json()["total"], 3)

    def test_read_returns_the_page_and_unknown_paths_return_the_error_envelope(self):
        with self.client() as client:
            self.ingest(client, "guides/setup", "# Setup\nbody text")
            found = client.get("/v1/knowledge/pages/guides/setup")
            missing = client.get("/v1/knowledge/pages/guides/missing")
            missing_links = client.get("/v1/knowledge/pages/guides/missing/links")

        self.assertEqual(found.status_code, 200)
        self.assertEqual(found.json()["content"], "# Setup\nbody text")
        self.assertEqual(missing.status_code, 404)
        self.assertEqual(missing.json()["code"], "KNOWLEDGE_PAGE_NOT_FOUND")
        self.assertTrue(missing.json()["message"])
        self.assertEqual(missing_links.status_code, 404)

    def test_invalid_paths_are_rejected_with_a_client_error(self):
        with self.client() as client:
            relative = client.post("/v1/knowledge/pages", json={"path": "../secrets", "content": "x"})
            blank = client.post("/v1/knowledge/pages", json={"path": "  ", "content": "x"})
            missing_content = client.post("/v1/knowledge/pages", json={"path": "setup"})
            blank_title = client.post("/v1/knowledge/pages", json={"path": "setup", "content": "x", "title": "  "})

        self.assertEqual(relative.status_code, 400)
        self.assertEqual(relative.json()["code"], "KNOWLEDGE_INVALID_PATH")
        self.assertEqual(blank.status_code, 400)
        self.assertEqual(blank.json()["code"], "KNOWLEDGE_INVALID_PATH")
        self.assertEqual(missing_content.status_code, 422)
        self.assertEqual(blank_title.status_code, 422)

    def test_existing_pages_can_be_read_with_an_alternate_case(self):
        with self.client() as client:
            self.ingest(client, "Guides/Setup", "# Setup")
            found = client.get("/v1/knowledge/pages/GUIDES/Setup")

        self.assertEqual(found.status_code, 200)
        self.assertEqual(found.json()["path"], "guides/setup")

    def test_scope_isolation_uses_headers_and_query_parameters(self):
        with self.client() as client:
            client.post(
                "/v1/knowledge/pages",
                json={"path": "setup", "content": "# Alpha"},
                headers={"X-Team-Id": "alpha"},
            )
            hidden = client.get("/v1/knowledge/pages")
            by_header = client.get("/v1/knowledge/pages", headers={"X-Team-Id": "alpha"})
            by_query = client.get("/v1/knowledge/pages", params={"team_id": "alpha"})
            search = client.post(
                "/v1/knowledge/search",
                json={"query": "alpha"},
                headers={"X-Team-Id": "alpha"},
            )
            other = client.post(
                "/v1/knowledge/search",
                json={"query": "alpha"},
                headers={"X-Team-Id": "beta"},
            )

        self.assertEqual(hidden.json()["items"], [])
        self.assertEqual(len(by_header.json()["items"]), 1)
        self.assertEqual(len(by_query.json()["items"]), 1)
        self.assertEqual([hit["path"] for hit in search.json()["hits"]], ["setup"])
        self.assertEqual(other.json()["hits"], [])

    def test_search_ranks_pages_and_respects_top_k_and_min_score(self):
        with self.client() as client:
            self.ingest(client, "brushes", "# Gradient\nbrushes and gradient palettes")
            self.ingest(client, "palettes", "# Palettes\ngradient palettes")
            ranked = client.post("/v1/knowledge/search", json={"query": "gradient brushes", "topK": 1})
            strict = client.post("/v1/knowledge/search", json={"query": "gradient brushes", "minScore": 1.0})
            invalid_top_k = client.post("/v1/knowledge/search", json={"query": "gradient", "topK": 0})
            empty_query = client.post("/v1/knowledge/search", json={"query": ""})

        hits = ranked.json()["hits"]
        self.assertEqual([hit["path"] for hit in hits], ["brushes"])
        self.assertEqual(hits[0]["score"], 1.0)
        self.assertEqual([hit["path"] for hit in strict.json()["hits"]], ["brushes"])
        self.assertEqual(invalid_top_k.status_code, 422)
        self.assertEqual(empty_query.status_code, 422)


if __name__ == "__main__":
    unittest.main()
