"""Behavior checks for document cleaning, semantic slicing, and chunk identity."""

import unittest

from knowledge.chunks import KnowledgeChunk, chunk_content, clean_content, normalize_media_type
from knowledge.errors import KnowledgeMediaTypeError


class MediaTypeTest(unittest.TestCase):
    def test_supported_types_normalize_case_and_parameters(self):
        self.assertEqual(normalize_media_type("Text/Markdown; charset=utf-8"), "text/markdown")
        self.assertEqual(normalize_media_type(" text/plain "), "text/plain")

    def test_unknown_types_are_rejected_with_their_code(self):
        with self.assertRaises(KnowledgeMediaTypeError) as raised:
            normalize_media_type("application/pdf")

        self.assertEqual(raised.exception.code, "KNOWLEDGE_UNSUPPORTED_MEDIA_TYPE")


class CleanContentTest(unittest.TestCase):
    def test_markdown_cleaning_drops_frontmatter_comments_and_image_lines(self):
        content = "---\ntitle: x\n---\n# Setup\n<!-- note -->\n![shot](a.png)\n\ntext\n\n\n\nmore"

        self.assertEqual(clean_content(content, markdown=True), "# Setup\n\ntext\n\nmore")

    def test_plain_text_keeps_markdown_like_markers(self):
        content = "---\nliteral\n---\n\n\n\nbody"

        self.assertEqual(clean_content(content, markdown=False), "---\nliteral\n---\n\nbody")


class ChunkBoundaryTest(unittest.TestCase):
    def test_short_documents_stay_a_single_chunk(self):
        chunks = chunk_content("# Setup\n\nGradient brushes.")

        self.assertEqual(chunks, ("# Setup\nGradient brushes.",))

    def test_empty_documents_produce_no_chunks(self):
        self.assertEqual(chunk_content("   \n\n  "), ())

    def test_paragraphs_are_packed_until_the_chunk_is_full(self):
        content = "\n\n".join(f"paragraph {index} body" for index in range(3))

        chunks = chunk_content(content, max_chars=45, overlap=20)

        self.assertEqual(chunks[0], "paragraph 0 body\nparagraph 1 body")
        self.assertEqual(chunks[1], "paragraph 1 body\nparagraph 2 body")

    def test_long_paragraphs_respect_the_character_bound(self):
        content = " ".join(f"w{index:04d}" for index in range(400))

        chunks = chunk_content(content, max_chars=100, overlap=30)

        self.assertGreater(len(chunks), 1)
        for chunk in chunks:
            with self.subTest(chunk=chunk[:20]):
                self.assertLessEqual(len(chunk), 100)

    def test_adjacent_chunks_overlap_at_the_tail(self):
        content = " ".join(f"w{index:04d}" for index in range(400))

        chunks = chunk_content(content, max_chars=100, overlap=30)

        for previous, following in zip(chunks, chunks[1:]):
            with self.subTest(previous_tail=previous[-10:]):
                self.assertIn(previous[-10:], following)

    def test_every_word_survives_slicing(self):
        content = " ".join(f"token{index:03d}" for index in range(300))

        chunks = chunk_content(content, max_chars=90, overlap=20)

        joined = " ".join(chunks)
        for index in range(300):
            with self.subTest(token=index):
                self.assertIn(f"token{index:03d}", joined)

    def test_sentences_stay_whole_when_they_fit_a_chunk(self):
        content = " ".join(f"Sentence {index} explains gradient brushes." for index in range(12))

        chunks = chunk_content(content, max_chars=140, overlap=20)

        for chunk in chunks:
            with self.subTest(chunk=chunk):
                self.assertTrue(chunk.rstrip().endswith("."))

    def test_chinese_text_without_spaces_is_hard_split_under_the_bound(self):
        content = "知识库切片测试" * 60

        chunks = chunk_content(content, max_chars=120, overlap=20)

        self.assertGreater(len(chunks), 1)
        for chunk in chunks:
            with self.subTest(length=len(chunk)):
                self.assertLessEqual(len(chunk), 120)

    def test_impossible_slicing_parameters_are_rejected(self):
        with self.assertRaises(ValueError):
            chunk_content("body", max_chars=1)
        with self.assertRaises(ValueError):
            chunk_content("body", max_chars=10, overlap=9)


class ChunkIdentityTest(unittest.TestCase):
    def test_chunk_identity_and_reference_address_the_page_revision(self):
        chunk = KnowledgeChunk(
            path="guides/setup",
            index=2,
            title="Setup",
            revision=3,
            content="gradient brushes",
        )

        self.assertEqual(chunk.chunk_id, "guides/setup#chunk-002")
        self.assertEqual(chunk.reference, "knowledge://guides/setup#chunk-002")


if __name__ == "__main__":
    unittest.main()
