"""Wiring checks for the /skills route backed by the versioned skill store."""

import tempfile
import unittest
from pathlib import Path

from fastapi.testclient import TestClient

from config.api import API_PREFIX
from entry import main as entry_main
from skills.store import SkillStore


class SkillRouteTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = SkillStore(Path(self._temporary.name))
        self._previous = entry_main._skill_store
        entry_main._skill_store = self.store
        self.addCleanup(self._restore)
        self.client = TestClient(entry_main.app)
        self.addCleanup(self.client.close)

    def _restore(self) -> None:
        entry_main._skill_store = self._previous

    def test_skills_are_listed_from_the_store(self):
        self.store.put("poster-lab", 1, "Draft poster beats.", description="Poster lab skill")

        response = self.client.get(API_PREFIX + "/skills")

        self.assertEqual(response.status_code, 200)
        self.assertEqual(
            response.json()["skills"],
            [{"name": "poster-lab", "version": 1, "description": "Poster lab skill"}],
        )

    def test_disabled_versions_disappear_from_the_listing(self):
        self.store.put("poster-lab", 1, "First version.")
        self.store.put("poster-lab", 2, "Second version.")
        self.store.disable("poster-lab", 1)

        response = self.client.get(API_PREFIX + "/skills")

        self.assertEqual(response.status_code, 200)
        self.assertEqual(
            [(skill["name"], skill["version"]) for skill in response.json()["skills"]],
            [("poster-lab", 2)],
        )
