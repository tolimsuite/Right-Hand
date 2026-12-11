"""Behavior checks for the file-backed prompt registry."""

import tempfile
import unittest
from pathlib import Path

from prompts.registry import PromptRegistry, select_prompt


def write_prompt(directory: Path, filename: str, *, name: str, version: str, body: str = "Answer the request.") -> None:
    (directory / filename).write_text(
        f'---\nname: {name}\nversion: "{version}"\ndescription: {name} prompt\n---\n\n{body}\n',
        encoding="utf-8",
    )


class BundledPromptTest(unittest.TestCase):
    def test_select_prompt_returns_the_latest_bundled_planner(self):
        prompt = select_prompt("planner")

        self.assertEqual((prompt.name, prompt.version), ("planner", 1))
        self.assertIn("one to three", prompt.body)
        self.assertTrue(prompt.description)


class PromptRegistryTest(unittest.TestCase):
    def test_put_writes_parseable_versions_and_get_prefers_the_latest(self):
        with tempfile.TemporaryDirectory() as directory:
            registry = PromptRegistry(Path(directory))

            first = registry.put("planner", 1, "Plan one beat.", description="planner prompt")
            second = registry.put("planner", 2, "Plan two beats.", description="planner prompt")
            latest = registry.get("planner")

            self.assertEqual((first.version, first.body), (1, "Plan one beat."))
            self.assertEqual((second.version, latest.version, latest.body), (2, 2, "Plan two beats."))
            self.assertEqual(
                [(prompt.name, prompt.version) for prompt in registry.list()],
                [("planner", 1), ("planner", 2)],
            )
            self.assertEqual(registry.get("planner", 1).body, "Plan one beat.")

    def test_select_prompt_with_a_directory_pins_a_version(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_prompt(root, "planner@1.md", name="planner", version="1", body="first body")
            write_prompt(root, "planner@2.md", name="planner", version="2", body="second body")

            latest = select_prompt("planner", directory=root)
            pinned = select_prompt("planner", 1, directory=root)

        self.assertEqual((latest.version, latest.body), (2, "second body"))
        self.assertEqual((pinned.version, pinned.body), (1, "first body"))

    def test_unknown_prompts_and_versions_raise_lookup_errors(self):
        with tempfile.TemporaryDirectory() as directory:
            registry = PromptRegistry(Path(directory))
            registry.put("planner", 1, "Plan one beat.")

            with self.assertRaises(LookupError) as missing_error:
                registry.get("missing")
            with self.assertRaises(LookupError) as version_error:
                registry.get("planner", 9)

        self.assertEqual(str(missing_error.exception), "prompt_not_found: missing")
        self.assertEqual(str(version_error.exception), "prompt_not_found: planner@9")

    def test_invalid_put_arguments_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            registry = PromptRegistry(Path(directory))

            with self.assertRaises(ValueError) as name_error:
                registry.put("Bad Name", 1, "body")
            with self.assertRaises(ValueError) as version_error:
                registry.put("planner", 0, "body")
            with self.assertRaises(ValueError) as body_error:
                registry.put("planner", 1, "   ")

        self.assertIn("prompt_invalid_name", str(name_error.exception))
        self.assertIn("prompt_invalid_version", str(version_error.exception))
        self.assertEqual(str(body_error.exception), "prompt_empty_body: planner@1")

    def test_malformed_documents_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "planner@1.md").write_text("name: planner\nversion: 1\nno frontmatter\n", encoding="utf-8")
            (root / "other@1.md").write_text(
                '---\nname: renamed\nversion: "1"\n---\n\nbody\n',
                encoding="utf-8",
            )

            with self.assertRaises(ValueError) as header_error:
                PromptRegistry(root).list()

        self.assertIn("prompt_invalid_frontmatter", str(header_error.exception))

    def test_frontmatter_name_must_match_the_file_name(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_prompt(root, "planner@1.md", name="other", version="1")

            with self.assertRaises(ValueError) as raised:
                PromptRegistry(root).get("planner")

        self.assertIn("prompt_invalid_frontmatter", str(raised.exception))
