"""Behavior checks for knowledge ingest, persistence, listing, and link graph operations."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from knowledge import service
from knowledge.errors import KnowledgePageNotFoundError
from write.persistence import MemoryStore, open_store

STAMP = datetime(2026, 4, 1, 9, 0, tzinfo=UTC)


class KnowledgeStoreTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)


class IngestTest(KnowledgeStoreTestCase):
    def test_ingest_stores_a_page_with_a_heading_title_and_resolved_links(self):
        record = service.ingest(
            self.store,
            "Guides/Setup",
            "# Setup\nSee [[Release Notes]] and [[guides/setup]].",
            now=STAMP,
        )

        self.assertEqual(record.path, "guides/setup")
        self.assertEqual(record.title, "Setup")
        self.assertEqual(record.revision, 1)
        self.assertEqual(record.updated_at, STAMP)
        self.assertEqual(self.store.knowledge_links_from("guides/setup"), ["guides/setup", "release-notes"])

    def test_reingesting_identical_content_keeps_the_revision(self):
        first = service.ingest(self.store, "setup", "# Setup\nbody", now=STAMP)
        second = service.ingest(self.store, "/SETUP/", "# Setup\nbody", now=STAMP)

        self.assertEqual(first.revision, 1)
        self.assertEqual(second.revision, 1)

    def test_reingesting_changed_content_bumps_the_revision_and_refreshes_links(self):
        service.ingest(self.store, "setup", "# Setup\nSee [[old target]]", now=STAMP)
        updated = service.ingest(self.store, "setup", "# Setup\nSee [[new target]]", now=STAMP)

        self.assertEqual(updated.revision, 2)
        self.assertEqual(self.store.knowledge_links_from("setup"), ["new-target"])

    def test_explicit_title_overrides_the_heading(self):
        record = service.ingest(self.store, "notes", "# Draft\nbody", title="Release Notes", now=STAMP)

        self.assertEqual(record.title, "Release Notes")

    def test_blank_explicit_title_is_rejected(self):
        with self.assertRaises(ValueError):
            service.ingest(self.store, "notes", "# Draft", title="   ", now=STAMP)

    def test_pages_and_links_survive_reopen(self):
        with tempfile.TemporaryDirectory() as directory:
            store = open_store(directory)
            service.ingest(store, "setup", "# Setup\nSee [[release notes]]", now=STAMP)
            store.close()

            reopened = open_store(directory)
            self.addCleanup(reopened.close)

            self.assertEqual(service.page(reopened, "SETUP").title, "Setup")
            self.assertEqual(service.links(reopened, "setup").outbound, ("release-notes",))


class PageReadTest(KnowledgeStoreTestCase):
    def test_missing_pages_raise_not_found(self):
        with self.assertRaises(KnowledgePageNotFoundError):
            service.page(self.store, "missing")

    def test_listing_is_paginated_in_path_order(self):
        for path in ("c", "a", "b"):
            service.ingest(self.store, path, f"# {path}", now=STAMP)

        first = service.list_pages(self.store, page_number=1, size=2)
        second = service.list_pages(self.store, page_number=2, size=2)

        self.assertEqual([record.path for record in first.items], ["a", "b"])
        self.assertEqual(first.page, 1)
        self.assertEqual(first.size, 2)
        self.assertEqual(first.total, 3)
        self.assertEqual([record.path for record in second.items], ["c"])
        self.assertEqual(second.total, 3)

    def test_listing_isolates_scopes(self):
        service.ingest(self.store, "setup", "# Setup", now=STAMP, team_id="alpha")
        service.ingest(self.store, "setup", "# Other", now=STAMP, team_id="beta")

        alpha = service.list_pages(self.store, team_id="alpha")
        beta = service.list_pages(self.store, team_id="beta")

        self.assertEqual([record.title for record in alpha.items], ["Setup"])
        self.assertEqual([record.title for record in beta.items], ["Other"])
        self.assertEqual(service.list_pages(self.store).total, 0)

    def test_invalid_page_sizes_are_rejected(self):
        with self.assertRaises(ValueError):
            service.list_pages(self.store, page_number=0)
        with self.assertRaises(ValueError):
            service.list_pages(self.store, size=service.MAX_PAGE_SIZE + 1)


class LinkGraphTest(KnowledgeStoreTestCase):
    def test_links_expose_outbound_and_inbound_neighbors(self):
        service.ingest(self.store, "setup", "# Setup\n[[release notes]]", now=STAMP)
        service.ingest(self.store, "release-notes", "# Release Notes\n[[setup]]", now=STAMP)
        service.ingest(self.store, "unrelated", "# Unrelated\n[[setup]]", now=STAMP)

        graph = service.links(self.store, "/Setup/")

        self.assertEqual(graph.path, "setup")
        self.assertEqual(graph.outbound, ("release-notes",))
        self.assertEqual(graph.inbound, ("release-notes", "unrelated"))

    def test_links_for_a_missing_page_raise_not_found(self):
        with self.assertRaises(KnowledgePageNotFoundError):
            service.links(self.store, "missing")

    def test_links_do_not_leak_across_scopes(self):
        service.ingest(self.store, "setup", "# Setup\n[[beta only]]", now=STAMP, team_id="alpha")
        service.ingest(self.store, "other", "# Other\n[[setup]]", now=STAMP, team_id="beta")

        graph = service.links(self.store, "setup", team_id="alpha")

        self.assertEqual(graph.outbound, ("beta-only",))
        self.assertEqual(graph.inbound, ())


class StoreIsolationTest(unittest.TestCase):
    def test_pages_of_one_scope_are_invisible_to_another(self):
        with tempfile.TemporaryDirectory() as directory:
            store: MemoryStore = open_store(directory)
            self.addCleanup(store.close)
            service.ingest(store, "setup", "# Setup", now=STAMP, team_id="alpha", user_id="u1")

            self.assertIsNone(store.knowledge_page("setup", team_id="alpha", user_id="u2"))
            self.assertIsNotNone(store.knowledge_page("setup", team_id="alpha", user_id="u1"))
