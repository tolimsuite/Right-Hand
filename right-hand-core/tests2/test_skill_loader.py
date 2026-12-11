"""Behavior checks for the versioned Markdown skill loader."""

import tempfile
import unittest
from pathlib import Path

from skills.loader import DEFAULT_SKILL_NAME, DEFAULT_SKILL_VERSION, list_skills, load_skill


def write_skill(directory: Path, filename: str, *, name: str, version: str, body: str = "Follow the request.") -> None:
    (directory / filename).write_text(
        f"---\nname: {name}\nversion: \"{version}\"\ndescription: {name} skill\n---\n\n{body}\n",
        encoding="utf-8",
    )


class SkillLoaderTest(unittest.TestCase):
    def test_default_skill_is_storyboard_version_one(self):
        skill = load_skill(DEFAULT_SKILL_NAME)

        self.assertEqual((skill.name, skill.version), ("storyboard", 1))
        self.assertEqual(skill.version, DEFAULT_SKILL_VERSION)
        self.assertTrue(skill.description)
        self.assertIn("one to three", skill.body.lower())

    def test_explicit_version_returns_the_requested_skill(self):
        skill = load_skill("storyboard", 1)

        self.assertEqual((skill.name, skill.version), ("storyboard", 1))

    def test_list_skills_sorts_names_and_versions(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_skill(root, "custom@1.md", name="custom", version="1", body="first body")
            write_skill(root, "custom@2.md", name="custom", version="2", body="second body")

            skills = list_skills(root)

        self.assertEqual([(skill.name, skill.version) for skill in skills], [("custom", 1), ("custom", 2)])

    def test_load_skill_prefers_the_highest_version_unless_one_is_pinned(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_skill(root, "custom@1.md", name="custom", version="1", body="first body")
            write_skill(root, "custom@2.md", name="custom", version="2", body="second body")

            latest = load_skill("custom", directory=root)
            pinned = load_skill("custom", 1, directory=root)

        self.assertEqual((latest.name, latest.version, latest.body), ("custom", 2, "second body"))
        self.assertEqual((pinned.name, pinned.version, pinned.body), ("custom", 1, "first body"))

    def test_malformed_frontmatter_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "custom@1.md").write_text("name: custom\nversion: 1\nbody without frontmatter\n", encoding="utf-8")

            with self.assertRaises(ValueError) as raised:
                list_skills(root)

        self.assertIn("skill_invalid_frontmatter", str(raised.exception))

    def test_frontmatter_name_must_match_the_file_name(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_skill(root, "custom@1.md", name="other", version="1")

            with self.assertRaises(ValueError) as raised:
                list_skills(root)

        self.assertIn("skill_invalid_frontmatter", str(raised.exception))

    def test_unknown_skill_raises_a_lookup_error(self):
        with self.assertRaises(LookupError) as raised:
            load_skill("missing-skill")

        self.assertEqual(str(raised.exception), "skill_not_found: missing-skill")
