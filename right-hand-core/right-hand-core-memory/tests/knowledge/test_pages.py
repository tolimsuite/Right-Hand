"""Behavior checks for path normalization, title derivation, and wikilink extraction."""

import unittest

from knowledge.errors import KnowledgePathError
from knowledge.pages import derive_title, extract_links, normalize_path


class NormalizePathTest(unittest.TestCase):
    def test_paths_are_lowercased_with_slashes_and_without_edges(self):
        self.assertEqual(normalize_path("/Guides/Setup Guide/"), "guides/setup-guide")
        self.assertEqual(normalize_path("guides//setup"), "guides/setup")

    def test_backslashes_and_whitespace_are_canonicalized(self):
        self.assertEqual(normalize_path(" Guides\\Release Notes "), "guides/release-notes")

    def test_empty_and_relative_paths_are_rejected(self):
        for raw in ("", "   ", "/", "guides/../secrets", "./setup"):
            with self.subTest(raw=raw):
                with self.assertRaises(KnowledgePathError) as raised:
                    normalize_path(raw)
                self.assertEqual(raised.exception.code, "KNOWLEDGE_INVALID_PATH")


class DeriveTitleTest(unittest.TestCase):
    def test_title_comes_from_the_first_heading(self):
        self.assertEqual(derive_title("# Setup Guide\nbody text", "setup"), "Setup Guide")
        self.assertEqual(derive_title("intro\n## Release Notes ##\nbody", "release"), "Release Notes")

    def test_documents_without_a_heading_fall_back_to_the_path(self):
        self.assertEqual(derive_title("plain text", "guides/release-notes"), "release notes")


class ExtractLinksTest(unittest.TestCase):
    def test_wikilinks_resolve_case_insensitively_and_drop_alias_and_anchor(self):
        content = "See [[Guides/Setup|the setup guide]], [[guides/setup#Overview]], and [[Release Notes]]."

        self.assertEqual(extract_links(content), ("guides/setup", "release-notes"))

    def test_duplicate_links_collapse_to_one_target(self):
        self.assertEqual(extract_links("[[a]] [[A]] [[a#part]]"), ("a",))

    def test_content_without_wikilinks_has_no_links(self):
        self.assertEqual(extract_links("# Setup\nplain markdown"), ())

    def test_empty_wikilink_targets_are_rejected(self):
        for content in ("broken [[ ]] link", "broken [[|alias]] link"):
            with self.subTest(content=content):
                with self.assertRaises(KnowledgePathError):
                    extract_links(content)
