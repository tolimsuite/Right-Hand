"""Behavior checks for the knowledge source summaries and source deletion."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from knowledge import service
from knowledge.errors import KnowledgeSourceNotFoundError
from write.persistence import open_store

STAMP = datetime(2026, 4, 1, 9, 0, tzinfo=UTC)


def size_embedder(texts):
    return [[float(len(text)), 1.0] for text in texts]


class SourceTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)


class SourceSummaryTest(SourceTestCase):
    def test_sources_are_paginated_in_path_order_with_chunk_statistics(self):
        service.ingest_document(self.store, "charlie", "muted tones", now=STAMP)
        service.ingest_document(self.store, "alpha", "gradient brushes", embedder=size_embedder, now=STAMP)
        service.ingest_document(self.store, "bravo", "poster study", now=STAMP)

        first = service.sources(self.store, page_number=1, size=2)
        second = service.sources(self.store, page_number=2, size=2)

        self.assertEqual([source.path for source in first.items], ["alpha", "bravo"])
        self.assertEqual(first.page, 1)
        self.assertEqual(first.size, 2)
        self.assertEqual(first.total, 3)
        self.assertEqual([source.path for source in second.items], ["charlie"])
        self.assertEqual(second.total, 3)
        embedded = {source.path: source.embedded_chunks for source in first.items}
        self.assertEqual(embedded, {"alpha": 1, "bravo": 0})
        self.assertEqual([source.chunk_count for source in first.items], [1, 1])

    def test_sources_isolate_scopes(self):
        service.ingest_document(self.store, "setup", "gradient brushes", team_id="alpha", now=STAMP)

        self.assertEqual(service.sources(self.store, team_id="alpha").total, 1)
        self.assertEqual(service.sources(self.store, team_id="beta").total, 0)

    def test_invalid_page_sizes_are_rejected(self):
        with self.assertRaises(ValueError):
            service.sources(self.store, page_number=0)
        with self.assertRaises(ValueError):
            service.sources(self.store, size=service.MAX_PAGE_SIZE + 1)


class DeleteSourceTest(SourceTestCase):
    def test_delete_removes_the_page_its_chunks_and_search_hits(self):
        service.ingest_document(self.store, "setup", "gradient brushes", now=STAMP)

        service.delete_source(self.store, "/Setup/")

        self.assertIsNone(self.store.knowledge_page("setup"))
        self.assertEqual(self.store.knowledge_chunks(), [])
        self.assertEqual(service.search_chunks(self.store, "gradient brushes"), [])
        self.assertEqual(service.search(self.store, "gradient brushes"), [])
        self.assertEqual(service.sources(self.store).total, 0)

    def test_deleting_a_missing_source_raises_not_found(self):
        with self.assertRaises(KnowledgeSourceNotFoundError) as raised:
            service.delete_source(self.store, "missing")

        self.assertEqual(raised.exception.code, "KNOWLEDGE_SOURCE_NOT_FOUND")

    def test_delete_keeps_inbound_links_of_other_pages_like_page_deletion(self):
        service.ingest_document(self.store, "setup", "gradient brushes", now=STAMP)
        service.ingest_document(self.store, "notes", "See [[setup]]", now=STAMP)

        service.delete_source(self.store, "setup")

        self.assertEqual(self.store.knowledge_links_from("notes"), ["setup"])


if __name__ == "__main__":
    unittest.main()
