"""Behavior checks for chunk-level BM25 ranking and hybrid RRF fusion."""

import unittest

from knowledge.chunk_search import build_chunk_corpus, rank_chunks
from knowledge.chunks import KnowledgeChunk
from retrieval.embedder import MemoryRecallError


def chunk(path, content, *, index=1, title="Guide", vector=None):
    return KnowledgeChunk(
        path=path,
        index=index,
        title=title,
        revision=1,
        content=content,
        vector=vector,
    )


def keyword_embedder(texts):
    vectors = []
    for text in texts:
        if text == "gradient":
            vectors.append([1.0, 0.0])
        elif "poster" in text:
            vectors.append([1.0, 0.0])
        elif "brushes" in text:
            vectors.append([0.2, 1.0])
        else:
            vectors.append([0.5, 1.0])
    return vectors


def broken_embedder(texts):
    raise MemoryRecallError("embedding offline")


class KeywordRankingTest(unittest.TestCase):
    def test_chunks_matching_more_query_terms_rank_first(self):
        corpus = build_chunk_corpus([
            chunk("palettes", "gradient palette notes"),
            chunk("brushes", "gradient brushes and palettes"),
        ])

        hits = rank_chunks(corpus, "gradient brushes")

        self.assertEqual([hit.chunk.path for hit in hits], ["brushes", "palettes"])
        self.assertEqual([hit.score for hit in hits], [1.0, 0.5])

    def test_titles_take_part_in_matching(self):
        corpus = build_chunk_corpus([chunk("art", "poster study", title="Gradient Brushes")])

        hits = rank_chunks(corpus, "gradient brushes")

        self.assertEqual([hit.chunk.path for hit in hits], ["art"])

    def test_min_score_filters_weak_matches(self):
        corpus = build_chunk_corpus([
            chunk("brushes", "gradient brushes"),
            chunk("palettes", "gradient palettes"),
        ])

        loose = rank_chunks(corpus, "gradient brushes")
        strict = rank_chunks(corpus, "gradient brushes", min_score=0.75)

        self.assertEqual({hit.chunk.path for hit in loose}, {"brushes", "palettes"})
        self.assertEqual([hit.chunk.path for hit in strict], ["brushes"])

    def test_top_k_caps_the_result_length(self):
        corpus = build_chunk_corpus([
            chunk(f"page-{index}", f"gradient study {index}") for index in range(4)
        ])

        hits = rank_chunks(corpus, "gradient", top_k=2)

        self.assertEqual(len(hits), 2)

    def test_chunk_hits_carry_their_citation_reference(self):
        corpus = build_chunk_corpus([chunk("guides/setup", "gradient brushes", index=3)])

        hits = rank_chunks(corpus, "gradient")

        self.assertEqual(hits[0].chunk.reference, "knowledge://guides/setup#chunk-003")

    def test_empty_queries_and_corpora_return_nothing(self):
        corpus = build_chunk_corpus([chunk("brushes", "gradient brushes")])

        self.assertEqual(rank_chunks(corpus, ""), [])
        self.assertEqual(rank_chunks(corpus, "spreadsheet budget"), [])
        self.assertEqual(rank_chunks(build_chunk_corpus([]), "gradient"), [])
        self.assertEqual(rank_chunks(corpus, "gradient", top_k=0), [])

    def test_min_score_outside_the_unit_range_is_rejected(self):
        corpus = build_chunk_corpus([chunk("brushes", "gradient brushes")])

        with self.assertRaises(ValueError):
            rank_chunks(corpus, "gradient", min_score=1.5)


class HybridRankingTest(unittest.TestCase):
    def setUp(self):
        self.corpus = build_chunk_corpus([
            chunk("lexicon", "gradient brushes gradient", vector=(0.6, 1.0)),
            chunk("semantic", "poster study", vector=(1.0, 0.0)),
            chunk("weak", "gradient notes spreadsheet budgets", vector=(0.5, 1.0)),
        ])

    def test_vector_recall_adds_chunks_the_keyword_ranking_misses(self):
        keyword_only = rank_chunks(self.corpus, "gradient")
        hybrid = rank_chunks(self.corpus, "gradient", embedder=keyword_embedder)

        self.assertEqual([hit.chunk.path for hit in keyword_only], ["lexicon", "weak"])
        self.assertEqual([hit.chunk.path for hit in hybrid], ["lexicon", "weak", "semantic"])

    def test_chunks_in_both_rankings_beat_single_ranking_chunks(self):
        hybrid = rank_chunks(self.corpus, "gradient", embedder=keyword_embedder)

        self.assertEqual(hybrid[0].chunk.path, "lexicon")
        self.assertEqual(hybrid[-1].chunk.path, "semantic")
        self.assertEqual(hybrid[-1].score, 1.0)

    def test_embedding_failure_degrades_to_the_keyword_ranking(self):
        with self.assertLogs("knowledge.chunk_search", level="WARNING"):
            hybrid = rank_chunks(self.corpus, "gradient", embedder=broken_embedder)

        self.assertEqual([hit.chunk.path for hit in hybrid], ["lexicon", "weak"])

    def test_dimension_mismatch_degrades_to_the_keyword_ranking(self):
        mismatched = build_chunk_corpus([chunk("lexicon", "gradient brushes", vector=(1.0, 0.0, 0.0))])

        with self.assertLogs("knowledge.chunk_search", level="WARNING"):
            hits = rank_chunks(mismatched, "gradient", embedder=keyword_embedder)

        self.assertEqual([hit.chunk.path for hit in hits], ["lexicon"])

    def test_chunks_without_vectors_skip_the_vector_ranking(self):
        unembedded = build_chunk_corpus([chunk("lexicon", "gradient brushes")])

        hits = rank_chunks(unembedded, "gradient", embedder=keyword_embedder)

        self.assertEqual([hit.chunk.path for hit in hits], ["lexicon"])


if __name__ == "__main__":
    unittest.main()
