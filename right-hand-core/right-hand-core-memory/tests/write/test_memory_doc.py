"""Behavior checks for the memory document CAS tool."""

import tempfile
import unittest
from pathlib import Path

from write.memory_doc import merge_save, read
from write.persistence import MemoryStore, StoreConflictError, open_store


class MemoryDocTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def test_read_defaults_to_an_empty_document_at_revision_zero(self):
        self.assertEqual(read("doc", store=self.store), ("", 0))

    def test_merge_save_advances_the_revision_and_persists_content(self):
        first = merge_save("doc", "gradient palette notes", 0, store=self.store)
        second = merge_save("doc", "gradient palette notes; muted export", 1, store=self.store)

        self.assertEqual(first, 1)
        self.assertEqual(second, 2)
        self.assertEqual(read("doc", store=self.store), ("gradient palette notes; muted export", 2))

    def test_stale_expected_revision_is_a_cas_conflict(self):
        merge_save("doc", "first", 0, store=self.store)

        with self.assertRaises(StoreConflictError) as raised:
            merge_save("doc", "stale", 0, store=self.store)

        self.assertEqual(raised.exception.code, "20002")
        self.assertEqual(read("doc", store=self.store), ("first", 1))

    def test_documents_are_isolated_per_scope(self):
        merge_save("doc", "team a", 0, store=self.store, team_id="alpha")

        self.assertEqual(read("doc", store=self.store, team_id="beta"), ("", 0))
        self.assertEqual(read("doc", store=self.store, team_id="alpha"), ("team a", 1))

    def test_negative_revision_and_non_text_content_are_rejected(self):
        with self.assertRaises(ValueError):
            merge_save("doc", "text", -1, store=self.store)
        with self.assertRaises(ValueError):
            merge_save("doc", b"bytes", 0, store=self.store)


if __name__ == "__main__":
    unittest.main()
