"""Wiring checks for the knowledge ingest, source management, and hybrid search HTTP faces."""

import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient

from config.api import API_PREFIX
from entry import knowledge_routes
from entry import main as entry_main
from write.persistence import MemoryStore, open_store

KNOWLEDGE_PREFIX = API_PREFIX + "/knowledge"


def size_embedder(texts):
    return [[float(len(text)), 1.0] for text in texts]


class KnowledgeRouteTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)
        self._previous_store = entry_main._memory_store
        entry_main._memory_store = self.store
        self.addCleanup(self._restore_store)
        embedder = patch.object(knowledge_routes, "_configured_embedder", lambda: None)
        embedder.start()
        self.addCleanup(embedder.stop)
        self.client = TestClient(entry_main.app)
        self.addCleanup(self.client.close)

    def _restore_store(self):
        entry_main._memory_store = self._previous_store

    def ingest(self, path, content, **extra):
        return self.client.post(
            f"{KNOWLEDGE_PREFIX}/ingest",
            json={"path": path, "content": content, **extra},
        )


class IngestRouteTest(KnowledgeRouteTestCase):
    def test_ingest_returns_chunk_counts_and_keeps_the_raw_page(self):
        content = "# Setup\n\nGradient brushes for posters."

        response = self.ingest("Guides/Setup", content)

        self.assertEqual(response.status_code, 201)
        body = response.json()
        self.assertEqual(body["path"], "guides/setup")
        self.assertEqual(body["title"], "Setup")
        self.assertEqual(body["revision"], 1)
        self.assertEqual(body["mediaType"], "text/markdown")
        self.assertEqual(body["chunkCount"], 1)
        self.assertEqual(body["embeddedChunks"], 0)
        self.assertEqual(response.headers["Location"], f"{KNOWLEDGE_PREFIX}/pages/guides/setup")
        page = self.client.get(f"{KNOWLEDGE_PREFIX}/pages/guides/setup")
        self.assertEqual(page.json()["content"], content)

    def test_ingest_rejects_unsupported_media_types(self):
        response = self.ingest("guide", "body", mediaType="application/pdf")

        self.assertEqual(response.status_code, 415)
        self.assertEqual(response.json()["code"], "KNOWLEDGE_UNSUPPORTED_MEDIA_TYPE")

    def test_ingest_rejects_relative_paths(self):
        response = self.ingest("../escape", "body")

        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["code"], "KNOWLEDGE_INVALID_PATH")

    def test_ingest_uses_the_configured_embedder(self):
        with patch.object(knowledge_routes, "_configured_embedder", lambda: size_embedder):
            response = self.ingest("guide", "# Guide\n\ngradient brushes")

        self.assertEqual(response.status_code, 201)
        body = response.json()
        self.assertEqual(body["chunkCount"], 1)
        self.assertEqual(body["embeddedChunks"], 1)


class SearchRouteTest(KnowledgeRouteTestCase):
    def test_search_returns_page_hits_and_chunk_citations(self):
        self.ingest("poster-playbook", "# Poster playbook\n\nUse gradient brushes for every poster.")

        response = self.client.post(
            f"{KNOWLEDGE_PREFIX}/search",
            json={"query": "gradient brushes"},
        )

        self.assertEqual(response.status_code, 200)
        body = response.json()
        self.assertEqual([hit["path"] for hit in body["hits"]], ["poster-playbook"])
        self.assertEqual([chunk["path"] for chunk in body["chunks"]], ["poster-playbook"])
        chunk = body["chunks"][0]
        self.assertEqual(chunk["chunkId"], "poster-playbook#chunk-001")
        self.assertEqual(chunk["reference"], "knowledge://poster-playbook#chunk-001")
        self.assertEqual(chunk["revision"], 1)
        self.assertIn("gradient brushes", chunk["snippet"])
        self.assertGreater(chunk["score"], 0.0)

    def test_search_isolates_scopes(self):
        self.client.post(
            f"{KNOWLEDGE_PREFIX}/ingest",
            json={"path": "alpha-only", "content": "gradient brushes"},
            headers={"X-Team-Id": "alpha"},
        )

        scoped = self.client.post(
            f"{KNOWLEDGE_PREFIX}/search",
            json={"query": "gradient brushes"},
            headers={"X-Team-Id": "beta"},
        )
        own_scope = self.client.post(
            f"{KNOWLEDGE_PREFIX}/search",
            json={"query": "gradient brushes"},
            headers={"X-Team-Id": "alpha"},
        )

        self.assertEqual(scoped.status_code, 200)
        self.assertEqual(scoped.json(), {"hits": [], "chunks": []})
        self.assertEqual([hit["path"] for hit in own_scope.json()["hits"]], ["alpha-only"])


class SourcesRouteTest(KnowledgeRouteTestCase):
    def test_sources_are_paginated_with_chunk_statistics(self):
        self.ingest("alpha", "gradient brushes")
        self.ingest("bravo", "muted tones")

        response = self.client.get(f"{KNOWLEDGE_PREFIX}/sources", params={"page": 2, "size": 1})

        self.assertEqual(response.status_code, 200)
        body = response.json()
        self.assertEqual(body["page"], 2)
        self.assertEqual(body["size"], 1)
        self.assertEqual(body["total"], 2)
        self.assertEqual([item["path"] for item in body["items"]], ["bravo"])
        self.assertEqual(body["items"][0]["chunkCount"], 1)
        self.assertEqual(body["items"][0]["embeddedChunks"], 0)

    def test_delete_source_clears_the_page_and_reports_missing_sources(self):
        self.ingest("guide", "gradient brushes")

        deleted = self.client.delete(f"{KNOWLEDGE_PREFIX}/sources/guide")
        missing = self.client.delete(f"{KNOWLEDGE_PREFIX}/sources/guide")
        page = self.client.get(f"{KNOWLEDGE_PREFIX}/pages/guide")

        self.assertEqual(deleted.status_code, 204)
        self.assertEqual(missing.status_code, 404)
        self.assertEqual(missing.json()["code"], "KNOWLEDGE_SOURCE_NOT_FOUND")
        self.assertEqual(page.status_code, 404)


if __name__ == "__main__":
    unittest.main()
