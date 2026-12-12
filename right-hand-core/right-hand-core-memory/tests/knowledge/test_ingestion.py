"""Behavior checks for document ingestion, chunk persistence, and re-ingest versioning."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from knowledge import service
from knowledge.errors import KnowledgeMediaTypeError
from retrieval.embedder import MemoryRecallError
from write.persistence import open_store

STAMP = datetime(2026, 4, 1, 9, 0, tzinfo=UTC)


def size_embedder(texts):
    return [[float(len(text)), 1.0] for text in texts]


def broken_embedder(texts):
    raise MemoryRecallError("embedding offline")


class KnowledgeIngestTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)


class IngestDocumentTest(KnowledgeIngestTestCase):
    def test_ingest_persists_chunks_and_keeps_the_raw_page_content(self):
        content = "# Setup\n\nGradient brushes.\n\nPoster study."

        result = service.ingest_document(self.store, "Guides/Setup", content, now=STAMP)

        self.assertEqual(result.page.path, "guides/setup")
        self.assertEqual(result.page.title, "Setup")
        self.assertEqual(result.media_type, "text/markdown")
        self.assertEqual(result.chunk_count, 1)
        self.assertEqual(result.embedded_chunks, 0)
        self.assertEqual(service.page(self.store, "guides/setup").content, content)
        chunks = self.store.knowledge_chunks()
        self.assertEqual([chunk.chunk_id for chunk in chunks], ["guides/setup#chunk-001"])
        self.assertEqual(chunks[0].revision, 1)
        self.assertEqual(chunks[0].content, "# Setup\nGradient brushes.\nPoster study.")

    def test_reingesting_identical_content_keeps_the_revision_and_chunks(self):
        content = "# Setup\n\nGradient brushes."

        first = service.ingest_document(self.store, "guides/setup", content, now=STAMP)
        revision_after_first = self.store.knowledge_revision()
        second = service.ingest_document(self.store, "/GUIDES/Setup/", content, now=STAMP)

        self.assertEqual(first.page.revision, 1)
        self.assertEqual(second.page.revision, 1)
        self.assertEqual(second.chunk_count, 1)
        self.assertEqual(self.store.knowledge_revision(), revision_after_first)
        self.assertEqual(
            [chunk.chunk_id for chunk in self.store.knowledge_chunks()],
            ["guides/setup#chunk-001"],
        )

    def test_reingesting_changed_content_bumps_the_revision_and_replaces_chunks(self):
        service.ingest_document(self.store, "guide", "gradient brushes only", now=STAMP)

        updated = service.ingest_document(self.store, "guide", "muted palettes only", now=STAMP)

        self.assertEqual(updated.page.revision, 2)
        self.assertEqual(
            [chunk.content for chunk in self.store.knowledge_chunks()],
            ["muted palettes only"],
        )
        self.assertEqual(service.search_chunks(self.store, "gradient brushes"), [])
        self.assertEqual(
            [hit.chunk.path for hit in service.search_chunks(self.store, "muted palettes")],
            ["guide"],
        )

    def test_markdown_syntax_noise_does_not_reach_chunks(self):
        content = "---\ntitle: x\n---\n<!-- note -->\n![shot](a.png)\n\ngradient brushes"

        service.ingest_document(self.store, "guide", content, now=STAMP)

        self.assertEqual(
            [chunk.content for chunk in self.store.knowledge_chunks()],
            ["gradient brushes"],
        )

    def test_plain_text_media_type_keeps_frontmatter_like_lines(self):
        content = "---\nliteral\ngradient brushes"

        result = service.ingest_document(self.store, "guide", content, "text/plain", now=STAMP)

        self.assertEqual(result.media_type, "text/plain")
        self.assertEqual(
            [chunk.content for chunk in self.store.knowledge_chunks()],
            ["---\nliteral\ngradient brushes"],
        )

    def test_unsupported_media_types_are_rejected(self):
        with self.assertRaises(KnowledgeMediaTypeError):
            service.ingest_document(self.store, "guide", "body", "application/pdf", now=STAMP)

        self.assertIsNone(self.store.knowledge_page("guide"))

    def test_embedder_persists_a_vector_for_every_chunk(self):
        result = service.ingest_document(
            self.store, "guide", "gradient brushes", embedder=size_embedder, now=STAMP
        )

        self.assertEqual(result.chunk_count, 1)
        self.assertEqual(result.embedded_chunks, 1)
        self.assertEqual(self.store.knowledge_chunks()[0].vector, (16.0, 1.0))

    def test_embedding_failure_falls_back_to_bm25_with_a_warning(self):
        with self.assertLogs("knowledge.service", level="WARNING"):
            result = service.ingest_document(
                self.store, "guide", "gradient brushes", embedder=broken_embedder, now=STAMP
            )

        self.assertEqual(result.chunk_count, 1)
        self.assertEqual(result.embedded_chunks, 0)
        self.assertIsNone(self.store.knowledge_chunks()[0].vector)
        self.assertEqual(
            [hit.chunk.path for hit in service.search_chunks(self.store, "gradient brushes")],
            ["guide"],
        )

    def test_reingesting_with_an_available_embedder_backfills_vectors(self):
        first = service.ingest_document(self.store, "guide", "gradient brushes", now=STAMP)
        second = service.ingest_document(
            self.store, "guide", "gradient brushes", embedder=size_embedder, now=STAMP
        )

        self.assertEqual(first.embedded_chunks, 0)
        self.assertEqual(second.page.revision, 1)
        self.assertEqual(second.embedded_chunks, 1)
        self.assertIsNotNone(self.store.knowledge_chunks()[0].vector)

    def test_whitespace_only_documents_store_no_chunks(self):
        result = service.ingest_document(self.store, "blank", "   \n\n   ", now=STAMP)

        self.assertEqual(result.chunk_count, 0)
        self.assertEqual(self.store.knowledge_chunks(), [])
        self.assertEqual(service.sources(self.store).items[0].chunk_count, 0)


if __name__ == "__main__":
    unittest.main()
