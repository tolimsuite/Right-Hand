"""Behavior checks for BM25 knowledge ranking, thresholds, and scope isolation."""

import tempfile
import unittest
from datetime import UTC, datetime

from knowledge import service
from knowledge.pages import KnowledgePage
from knowledge.search import rank
from write.persistence import open_store

STAMP = datetime(2026, 4, 1, 9, 0, tzinfo=UTC)


def page_record(path, title, content):
    return KnowledgePage(path=path, title=title, content=content, revision=1, updated_at=STAMP)


class RankTest(unittest.TestCase):
    def test_pages_matching_more_query_terms_rank_first(self):
        pages = [
            page_record("palettes", "Palettes", "gradient palettes"),
            page_record("brushes", "Gradient", "brushes and gradient palettes"),
        ]

        hits = rank(pages, "gradient brushes")

        self.assertEqual([hit.page.path for hit in hits], ["brushes", "palettes"])
        self.assertEqual([hit.score for hit in hits], [1.0, 0.5])

    def test_titles_take_part_in_matching(self):
        pages = [page_record("art", "Gradient Brushes", "poster study")]

        hits = rank(pages, "gradient brushes")

        self.assertEqual([hit.page.path for hit in hits], ["art"])
        self.assertEqual(hits[0].score, 1.0)

    def test_min_score_filters_weak_matches(self):
        pages = [
            page_record("brushes", "Gradient", "brushes and gradient palettes"),
            page_record("palettes", "Palettes", "gradient palettes"),
        ]

        default_hits = rank(pages, "gradient brushes")
        strict_hits = rank(pages, "gradient brushes", min_score=0.75)

        self.assertEqual({hit.page.path for hit in default_hits}, {"brushes", "palettes"})
        self.assertEqual([hit.page.path for hit in strict_hits], ["brushes"])

    def test_top_k_caps_the_result_length(self):
        pages = [page_record(f"page-{index}", "Gradient", f"gradient study {index}") for index in range(4)]

        hits = rank(pages, "gradient", top_k=2)

        self.assertEqual(len(hits), 2)

    def test_equal_scores_break_ties_by_path(self):
        pages = [
            page_record("zeta", "Gradient Brushes", "gradient brushes"),
            page_record("alpha", "Gradient Brushes", "gradient brushes"),
        ]

        hits = rank(pages, "gradient brushes")

        self.assertEqual([hit.page.path for hit in hits], ["alpha", "zeta"])

    def test_empty_queries_and_unknown_terms_return_nothing(self):
        pages = [page_record("brushes", "Gradient Brushes", "gradient brushes")]

        self.assertEqual(rank(pages, ""), [])
        self.assertEqual(rank(pages, "spreadsheet budget"), [])
        self.assertEqual(rank([], "gradient"), [])
        self.assertEqual(rank(pages, "gradient", top_k=0), [])

    def test_min_score_outside_the_unit_range_is_rejected(self):
        pages = [page_record("brushes", "Gradient Brushes", "gradient brushes")]

        with self.assertRaises(ValueError):
            rank(pages, "gradient", min_score=1.5)
        with self.assertRaises(ValueError):
            rank(pages, "gradient", min_score=-0.1)


class ScopedSearchTest(unittest.TestCase):
    def test_search_only_returns_pages_of_the_requested_scope(self):
        with tempfile.TemporaryDirectory() as directory:
            store = open_store(directory)
            self.addCleanup(store.close)
            service.ingest(store, "alpha-page", "# Alpha\nmuted palettes", now=STAMP, team_id="alpha")
            service.ingest(store, "beta-page", "# Beta\nmuted palettes", now=STAMP, team_id="beta")

            alpha_hits = service.search(store, "muted palettes", team_id="alpha")
            beta_hits = service.search(store, "muted palettes", team_id="beta")
            unscoped_hits = service.search(store, "muted palettes")

            self.assertEqual([hit.page.path for hit in alpha_hits], ["alpha-page"])
            self.assertEqual([hit.page.path for hit in beta_hits], ["beta-page"])
            self.assertEqual(unscoped_hits, [])
