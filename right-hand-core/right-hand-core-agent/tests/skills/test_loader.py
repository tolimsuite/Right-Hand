"""Behavior checks for the versioned Markdown skill loader."""

import tempfile
import unittest
from pathlib import Path

from skills.loader import DEFAULT_SKILL_NAME, DEFAULT_SKILL_VERSION, list_skills, load_skill


def skill_document(
    name: str,
    version: int | str,
    *,
    description: str = "Do the thing.",
    scope: str | None = None,
    body: str = "Keep the beats independent.",
) -> str:
    lines = ["---", f"name: {name}", f"version: {version}", f"description: {description}"]
    if scope is not None:
        lines.append(f"scope: {scope}")
    lines.extend(["---", "", body, ""])
    return "\n".join(lines)


class SkillDirectoryTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)

    def write(self, filename: str, document: str) -> Path:
        path = self.directory / filename
        path.write_text(document, encoding="utf-8")
        return path

    def test_lists_versioned_skills_sorted_by_name_and_version(self):
        self.write("beta@2.md", skill_document("beta", 2))
        self.write("alpha@3.md", skill_document("alpha", 3))
        self.write("beta@1.md", skill_document("beta", 1))

        skills = list_skills(self.directory)

        self.assertEqual([(skill.name, skill.version) for skill in skills], [("alpha", 3), ("beta", 1), ("beta", 2)])

    def test_ignores_files_that_do_not_match_the_versioned_name_pattern(self):
        self.write("alpha@1.md", skill_document("alpha", 1))
        self.write("README.md", "# Notes")
        self.write("Alpha@1.md", skill_document("alpha", 1))
        self.write("alpha@one.md", skill_document("alpha", "1"))
        self.write("alpha.md", skill_document("alpha", 1))

        skills = list_skills(self.directory)

        self.assertEqual([(skill.name, skill.version) for skill in skills], [("alpha", 1)])

    def test_accepts_multi_part_names_and_string_paths(self):
        self.write("my.skill-v2@4.md", skill_document("my.skill-v2", 4))

        skills = list_skills(str(self.directory))

        self.assertEqual([(skill.name, skill.version) for skill in skills], [("my.skill-v2", 4)])

    def test_empty_directory_lists_nothing(self):
        self.assertEqual(list_skills(self.directory), ())

    def test_parses_frontmatter_metadata_and_body(self):
        self.write(
            "alpha@1.md",
            skill_document(
                "alpha",
                1,
                description='"Quoted: keep it"',
                scope="project",
                body="First line.\n\nSecond line.",
            ),
        )

        skill = list_skills(self.directory)[0]

        self.assertEqual(skill.name, "alpha")
        self.assertEqual(skill.version, 1)
        self.assertEqual(skill.description, "Quoted: keep it")
        self.assertEqual(skill.scope, "project")
        self.assertEqual(skill.body, "First line.\n\nSecond line.")

    def test_defaults_description_and_scope(self):
        self.write(
            "alpha@1.md",
            "---\nname: alpha\nversion: \"1\"\n---\n\nBody text.\n",
        )

        skill = list_skills(self.directory)[0]

        self.assertEqual(skill.description, "")
        self.assertEqual(skill.scope, "global")


class LoadSkillTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)

    def write(self, filename: str, document: str) -> None:
        (self.directory / filename).write_text(document, encoding="utf-8")

    def test_loads_the_highest_version_by_default(self):
        self.write("alpha@1.md", skill_document("alpha", 1, body="old body"))
        self.write("alpha@2.md", skill_document("alpha", 2, body="new body"))

        skill = load_skill("alpha", directory=self.directory)

        self.assertEqual((skill.version, skill.body), (2, "new body"))

    def test_loads_an_exact_version(self):
        self.write("alpha@1.md", skill_document("alpha", 1, body="old body"))
        self.write("alpha@2.md", skill_document("alpha", 2, body="new body"))

        skill = load_skill("alpha", 1, directory=self.directory)

        self.assertEqual((skill.version, skill.body), (1, "old body"))

    def test_missing_skill_raises_lookup_error(self):
        with self.assertRaises(LookupError) as raised:
            load_skill("absent", directory=self.directory)
        self.assertEqual(str(raised.exception), "skill_not_found: absent")

    def test_missing_version_raises_lookup_error_naming_the_version(self):
        self.write("alpha@1.md", skill_document("alpha", 1))

        with self.assertRaises(LookupError) as raised:
            load_skill("alpha", 2, directory=self.directory)
        self.assertEqual(str(raised.exception), "skill_not_found: alpha@2")


class ShippedLibraryTest(unittest.TestCase):
    def test_ships_the_default_storyboard_skill(self):
        skill = load_skill(DEFAULT_SKILL_NAME)

        self.assertEqual(skill.version, DEFAULT_SKILL_VERSION)
        self.assertTrue(skill.description)
        self.assertIn("beats", skill.body)

    def test_every_shipped_skill_parses(self):
        skills = list_skills()

        self.assertTrue(skills)
        for skill in skills:
            self.assertGreaterEqual(skill.version, 1)
            self.assertTrue(skill.body)


class InvalidSkillTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)

    def assert_invalid(self, document: str, message: str = "skill_invalid_frontmatter: broken@1.md") -> None:
        (self.directory / "broken@1.md").write_text(document, encoding="utf-8")

        with self.assertRaises(ValueError) as raised:
            list_skills(self.directory)
        self.assertEqual(str(raised.exception), message)

    def test_requires_frontmatter(self):
        self.assert_invalid("name: broken\nversion: 1\n\nBody.\n")

    def test_requires_a_closing_frontmatter_delimiter(self):
        self.assert_invalid("---\nname: broken\nversion: 1\n\nBody.\n")

    def test_rejects_a_header_line_without_a_separator(self):
        self.assert_invalid("---\nname broken\nversion: 1\n---\n\nBody.\n")

    def test_rejects_a_missing_version(self):
        self.assert_invalid("---\nname: broken\n---\n\nBody.\n")

    def test_rejects_a_non_integer_version(self):
        self.assert_invalid("---\nname: broken\nversion: one\n---\n\nBody.\n")

    def test_rejects_a_name_mismatch(self):
        self.assert_invalid("---\nname: other\nversion: 1\n---\n\nBody.\n")

    def test_rejects_a_version_mismatch(self):
        self.assert_invalid("---\nname: broken\nversion: 2\n---\n\nBody.\n")

    def test_rejects_an_empty_body(self):
        self.assert_invalid("---\nname: broken\nversion: 1\n---\n\n   \n", "skill_empty_body: broken@1.md")


if __name__ == "__main__":
    unittest.main()
