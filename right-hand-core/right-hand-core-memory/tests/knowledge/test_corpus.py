"""Behavior checks for the store-bound knowledge corpus cache and its revision refresh."""

import tempfile
import unittest
from concurrent.futures import ThreadPoolExecutor
from datetime import UTC, datetime
from pathlib import Path

from knowledge import service
from knowledge.pages import KnowledgePage
from knowledge.search import rank
from write.persistence import SCOPE_DEFAULT, MemoryStore, open_store

STAMP = datetime(2026, 4, 1, 9, 0, tzinfo=UTC)


class CountingMemoryStore(MemoryStore):
    def __init__(self, directory: str | Path) -> None:
        super().__init__(directory)
        self.page_reads = 0

    def knowledge_pages(
        self,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[KnowledgePage]:
        self.page_reads += 1
        return super().knowledge_pages(team_id=team_id, agent_id=agent_id, user_id=user_id)


class CorpusCacheTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        self.store = CountingMemoryStore(self.directory)
        self.addCleanup(self.store.close)

    def test_repeated_searches_read_the_scope_pages_once(self):
        service.ingest(self.store, "brushes", "# Gradient\nsoft brushes", now=STAMP)
        service.ingest(self.store, "palettes", "# Palettes\nmuted tones", now=STAMP)

        first = service.search(self.store, "gradient brushes")
        second = service.search(self.store, "muted tones")
        third = service.search(self.store, "gradient brushes")

        self.assertEqual(self.store.page_reads, 1)
        self.assertEqual([hit.page.path for hit in first], ["brushes"])
        self.assertEqual([hit.page.path for hit in second], ["palettes"])
        self.assertEqual([hit.page.path for hit in third], ["brushes"])

    def test_cached_scores_and_ordering_match_direct_ranking(self):
        service.ingest(self.store, "brushes", "# Gradient\nbrushes and gradient palettes", now=STAMP)
        service.ingest(self.store, "palettes", "# Palettes\ngradient palettes", now=STAMP)
        service.ingest(self.store, "studio", "# Studio\nmuted tones", now=STAMP)
        pages = MemoryStore.knowledge_pages(self.store)

        service.search(self.store, "gradient palettes")
        cached = service.search(self.store, "gradient brushes", top_k=2, min_score=0.4)
        direct = rank(pages, "gradient brushes", top_k=2, min_score=0.4)

        self.assertEqual([(hit.page.path, hit.score) for hit in cached], [(hit.page.path, hit.score) for hit in direct])
        self.assertEqual([hit.page.path for hit in cached], ["brushes", "palettes"])

    def test_saving_a_page_refreshes_the_cached_corpus(self):
        service.ingest(self.store, "brushes", "# Brushes\nsoft rounds", now=STAMP)
        self.assertEqual(service.search(self.store, "vivid washes"), [])

        service.ingest(self.store, "gradients", "# Gradients\nvivid washes", now=STAMP)

        hits = service.search(self.store, "vivid washes")
        self.assertEqual([hit.page.path for hit in hits], ["gradients"])
        self.assertEqual(self.store.page_reads, 2)

    def test_updating_a_page_replaces_its_cached_content(self):
        service.ingest(self.store, "studio", "# Studio\nmuted palettes", now=STAMP)
        self.assertEqual([hit.page.path for hit in service.search(self.store, "muted palettes")], ["studio"])

        service.ingest(self.store, "studio", "# Studio\nbright gradients", now=STAMP)

        self.assertEqual(service.search(self.store, "muted palettes"), [])
        self.assertEqual([hit.page.path for hit in service.search(self.store, "bright gradients")], ["studio"])
        self.assertEqual(self.store.page_reads, 2)

    def test_link_only_changes_refresh_the_cached_corpus(self):
        self.store.save_knowledge_page("studio", "Studio", "muted palettes", (), now=STAMP)
        service.search(self.store, "muted palettes")

        updated = self.store.save_knowledge_page("studio", "Studio", "muted palettes", ("palettes",), now=STAMP)
        hits = service.search(self.store, "muted palettes")

        self.assertEqual(updated.revision, 2)
        self.assertEqual([hit.page.path for hit in hits], ["studio"])
        self.assertEqual(self.store.page_reads, 2)

    def test_deleting_a_page_refreshes_the_cached_corpus(self):
        service.ingest(self.store, "brushes", "# Gradient\nsoft brushes", now=STAMP)
        service.ingest(self.store, "palettes", "# Palettes\nmuted tones", now=STAMP)
        service.search(self.store, "gradient brushes")

        self.assertTrue(self.store.delete_knowledge_page("brushes"))

        self.assertEqual(service.search(self.store, "gradient brushes"), [])
        self.assertEqual(self.store.page_reads, 2)

    def test_deleting_a_page_removes_its_outbound_links(self):
        service.ingest(self.store, "setup", "# Setup\n[[release notes]]", now=STAMP)
        service.ingest(self.store, "release-notes", "# Release Notes", now=STAMP)

        self.assertTrue(self.store.delete_knowledge_page("setup"))

        self.assertIsNone(self.store.knowledge_page("setup"))
        self.assertEqual(self.store.knowledge_links_from("setup"), [])
        self.assertEqual(self.store.knowledge_links_to("release-notes"), [])
        self.assertFalse(self.store.delete_knowledge_page("setup"))

    def test_scopes_keep_independent_corpora(self):
        service.ingest(self.store, "alpha-page", "# Alpha\nmuted palettes", now=STAMP, team_id="alpha")
        service.ingest(self.store, "beta-page", "# Beta\nmuted palettes", now=STAMP, team_id="beta")

        alpha_first = service.search(self.store, "muted palettes", team_id="alpha")
        alpha_second = service.search(self.store, "muted palettes", team_id="alpha")
        beta = service.search(self.store, "muted palettes", team_id="beta")

        self.assertEqual([hit.page.path for hit in alpha_first], ["alpha-page"])
        self.assertEqual(alpha_second, alpha_first)
        self.assertEqual([hit.page.path for hit in beta], ["beta-page"])
        self.assertEqual(service.search(self.store, "muted palettes"), [])
        self.assertEqual(self.store.page_reads, 3)

    def test_another_store_writing_pages_refreshes_the_corpus(self):
        self.assertEqual(service.search(self.store, "muted palettes"), [])

        other = open_store(self.directory)
        self.addCleanup(other.close)
        service.ingest(other, "palettes", "# Palettes\nmuted palettes", now=STAMP)

        first = service.search(self.store, "muted palettes")
        second = service.search(self.store, "muted palettes")

        self.assertEqual([hit.page.path for hit in first], ["palettes"])
        self.assertEqual(second, first)
        self.assertEqual(self.store.page_reads, 2)

    def test_a_reopened_store_reads_current_pages_instead_of_another_stores_corpus(self):
        service.ingest(self.store, "studio", "# Studio\nmuted palettes", now=STAMP)
        self.assertEqual([hit.page.path for hit in service.search(self.store, "muted palettes")], ["studio"])

        reopened = open_store(Path(self._temporary.name))
        self.addCleanup(reopened.close)
        service.ingest(reopened, "studio", "# Studio\nbright gradients", now=STAMP)

        self.assertEqual([hit.page.path for hit in service.search(reopened, "bright gradients")], ["studio"])
        self.assertEqual(service.search(reopened, "muted palettes"), [])

    def test_concurrent_searches_share_the_cached_corpus(self):
        service.ingest(self.store, "brushes", "# Gradient\nsoft brushes", now=STAMP)
        service.search(self.store, "gradient brushes")

        with ThreadPoolExecutor(max_workers=4) as pool:
            results = list(pool.map(lambda _: service.search(self.store, "gradient brushes"), range(8)))

        self.assertEqual(self.store.page_reads, 1)
        self.assertEqual({tuple(hit.page.path for hit in hits) for hits in results}, {("brushes",)})


if __name__ == "__main__":
    unittest.main()
