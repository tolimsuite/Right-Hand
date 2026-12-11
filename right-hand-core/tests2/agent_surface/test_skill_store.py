"""Behavior checks for the filesystem skill store and its scope handling."""

import tempfile
import unittest
from pathlib import Path

from skills.loader import Skill
from skills.store import SkillStore


def put_skill(store: SkillStore, name: str, version: int = 1, *, scope: str = "global", body: str = "Follow the request.") -> Skill:
    return store.put(name, version, body, description=f"{name} skill", scope=scope)


class SkillStoreFileTest(unittest.TestCase):
    def test_put_writes_a_parseable_versioned_document(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            store = SkillStore(root)

            skill = put_skill(store, "custom")

            self.assertEqual((skill.name, skill.version, skill.scope), ("custom", 1, "global"))
            self.assertEqual(skill.description, "custom skill")
            self.assertEqual(skill.body, "Follow the request.")
            self.assertTrue((root / "custom@1.md").is_file())
            self.assertEqual([(item.name, item.version) for item in store.list()], [("custom", 1)])

    def test_get_prefers_the_latest_version_unless_one_is_pinned(self):
        with tempfile.TemporaryDirectory() as directory:
            store = SkillStore(Path(directory))
            put_skill(store, "custom", 1, body="first body")
            put_skill(store, "custom", 2, body="second body")

            latest = store.get("custom")
            pinned = store.get("custom", 1)

        self.assertEqual((latest.version, latest.body), (2, "second body"))
        self.assertEqual((pinned.version, pinned.body), (1, "first body"))

    def test_put_overwrites_an_existing_version(self):
        with tempfile.TemporaryDirectory() as directory:
            store = SkillStore(Path(directory))
            put_skill(store, "custom", 1, body="first body")

            updated = put_skill(store, "custom", 1, body="revised body")

        self.assertEqual(updated.body, "revised body")

    def test_invalid_put_arguments_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            store = SkillStore(Path(directory))

            with self.assertRaises(ValueError) as name_error:
                store.put("Bad Name", 1, "body")
            with self.assertRaises(ValueError) as version_error:
                store.put("custom", 0, "body")
            with self.assertRaises(ValueError) as body_error:
                store.put("custom", 1, "   ")

        self.assertIn("skill_invalid_name", str(name_error.exception))
        self.assertIn("skill_invalid_version", str(version_error.exception))
        self.assertEqual(str(body_error.exception), "skill_empty_body: custom@1")


class SkillStoreStateTest(unittest.TestCase):
    def test_disabled_skills_leave_the_default_listing_and_reads(self):
        with tempfile.TemporaryDirectory() as directory:
            store = SkillStore(Path(directory))
            put_skill(store, "custom")

            store.disable("custom", 1)

            self.assertEqual(store.list(), ())
            self.assertEqual([(item.name, item.version) for item in store.list(include_disabled=True)], [("custom", 1)])
            with self.assertRaises(LookupError) as raised:
                store.get("custom")
            self.assertEqual(str(raised.exception), "skill_disabled: custom@1")

    def test_enable_restores_a_disabled_skill(self):
        with tempfile.TemporaryDirectory() as directory:
            store = SkillStore(Path(directory))
            put_skill(store, "custom")
            store.disable("custom", 1)

            store.enable("custom", 1)

            self.assertEqual([item.name for item in store.list()], ["custom"])
            self.assertEqual(store.get("custom").version, 1)

    def test_scope_filtering_and_scope_listing(self):
        with tempfile.TemporaryDirectory() as directory:
            store = SkillStore(Path(directory))
            put_skill(store, "shared", scope="global")
            put_skill(store, "local", scope="team")

            self.assertEqual([item.name for item in store.list(scope="team")], ["local"])
            self.assertEqual(store.scopes(), ("global", "team"))
            self.assertEqual(store.get("local").scope, "team")

    def test_unknown_skills_and_versions_raise_lookup_errors(self):
        with tempfile.TemporaryDirectory() as directory:
            store = SkillStore(Path(directory))
            put_skill(store, "custom")

            with self.assertRaises(LookupError) as version_error:
                store.get("custom", 9)
            with self.assertRaises(LookupError) as enable_error:
                store.enable("missing", 1)

        self.assertEqual(str(version_error.exception), "skill_not_found: custom@9")
        self.assertEqual(str(enable_error.exception), "skill_not_found: missing@1")


class BundledSkillScopeTest(unittest.TestCase):
    def test_the_bundled_storyboard_skill_defaults_to_the_global_scope(self):
        store = SkillStore()

        skill = store.get("storyboard", 1)

        self.assertEqual(skill.scope, "global")
        self.assertIn("global", store.scopes())
