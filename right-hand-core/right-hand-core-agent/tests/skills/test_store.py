"""Behavior checks for versioned skill persistence in the filesystem store."""

import tempfile
import unittest
from pathlib import Path

from skills.store import SkillStore


class SkillStorePersistenceTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)

    def test_put_writes_a_version_file_that_a_new_store_loads(self):
        store = SkillStore(self.directory)
        store.put("poster", 2, "Draft poster beats.", description="Poster skill", scope="team")

        reopened = SkillStore(self.directory)

        skill = reopened.get("poster", 2)
        self.assertEqual(skill.body, "Draft poster beats.")
        self.assertEqual(skill.description, "Poster skill")
        self.assertEqual(skill.scope, "team")
        self.assertEqual(reopened.scopes(), ("team",))

    def test_disable_hides_the_version_but_keeps_it_readable(self):
        store = SkillStore(self.directory)
        store.put("poster", 1, "First version.")
        store.put("poster", 2, "Second version.")

        store.disable("poster", 1)

        self.assertEqual([skill.version for skill in store.list()], [2])
        self.assertEqual(store.get("poster", 1, include_disabled=True).body, "First version.")
        with self.assertRaises(LookupError):
            store.get("poster", 1)
        store.enable("poster", 1)
        self.assertEqual([skill.version for skill in store.list()], [1, 2])

    def test_put_revalidates_name_version_and_body(self):
        store = SkillStore(self.directory)

        with self.assertRaises(ValueError):
            store.put("Poster", 1, "body")
        with self.assertRaises(ValueError):
            store.put("poster", 0, "body")
        with self.assertRaises(ValueError):
            store.put("poster", 1, "   ")
