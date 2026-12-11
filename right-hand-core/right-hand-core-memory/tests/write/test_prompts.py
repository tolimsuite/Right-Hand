"""Behavior checks for the file-backed prompt registry."""

import tempfile
import unittest
from pathlib import Path

from write.prompts import PromptRegistry


class PromptRegistryTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.registry = PromptRegistry(Path(self._temporary.name))

    def test_put_and_get_round_trip_the_content(self):
        record = self.registry.put("memory-extract", 1, "Extract durable atoms.")

        self.assertEqual(record.version, 1)
        loaded = self.registry.get("memory-extract")
        self.assertEqual(loaded.content, "Extract durable atoms.")
        self.assertEqual(loaded.path.name, "memory-extract@1.md")
        self.assertEqual(self.registry.directory, Path(self._temporary.name) / "prompts")

    def test_get_defaults_to_the_highest_version(self):
        self.registry.put("recall", 1, "first")
        self.registry.put("recall", 3, "third")
        self.registry.put("recall", 2, "second")

        self.assertEqual(self.registry.get("recall").content, "third")
        self.assertEqual(self.registry.get("recall", 2).content, "second")

    def test_list_returns_every_stored_version(self):
        self.registry.put("recall", 1, "first")
        self.registry.put("summarize", 2, "second")

        listed = {(record.name, record.version) for record in self.registry.list()}

        self.assertEqual(listed, {("recall", 1), ("summarize", 2)})

    def test_missing_prompt_raises_key_error(self):
        with self.assertRaises(KeyError):
            self.registry.get("missing")
        with self.assertRaises(KeyError):
            self.registry.get("missing", 2)

    def test_put_overwrites_the_same_version(self):
        self.registry.put("recall", 1, "first")
        self.registry.put("recall", 1, "revised")

        self.assertEqual(self.registry.get("recall", 1).content, "revised")

    def test_invalid_names_versions_and_content_are_rejected(self):
        with self.assertRaises(ValueError):
            self.registry.put("../escape", 1, "text")
        with self.assertRaises(ValueError):
            self.registry.put("recall", 0, "text")
        with self.assertRaises(ValueError):
            self.registry.put("recall", 1, "   ")


if __name__ == "__main__":
    unittest.main()
