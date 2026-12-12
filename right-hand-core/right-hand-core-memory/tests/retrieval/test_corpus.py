"""Behavior checks for the store-bound recall corpus cache and its revision refresh."""

import tempfile
import unittest
from concurrent.futures import ThreadPoolExecutor
from datetime import UTC, datetime, timedelta
from pathlib import Path
from unittest import mock

from retrieval.hybrid import RecallStrategy, search
from write import atoms as atom_store
from write import lexicon
from write.atoms import MemoryAtom
from write.consolidate import DedupDecision, apply_decision
from write.persistence import SCOPE_DEFAULT, MemoryStore, open_store
from write.store import MemoryEntry, append

STAMP = datetime(2026, 5, 1, 9, 0, tzinfo=UTC)

VECTORS = {
    "gradient brushes": [1.0, 0.0],
    "gradient brushes for posters": [0.0, 1.0],
    "muted palettes for editors": [1.0, 0.2],
    "warm spotlight studies": [0.0, 1.0],
}


def atom(session, atom_id, content, *, priority=70):
    return MemoryAtom(
        atom_id=atom_id,
        session_id=session,
        kind="episodic",
        content=content,
        priority=priority,
        scene_name="studio",
        source_message_ids=(f"src-{atom_id}",),
        timestamps=(STAMP.isoformat(),),
        version=1,
        created_at=STAMP,
        updated_at=STAMP,
    )


class FakeEmbedder:
    def __call__(self, texts):
        return [VECTORS[text] for text in texts]


class CountingMemoryStore(MemoryStore):
    def __init__(self, directory: str | Path) -> None:
        super().__init__(directory)
        self.listed_reads = 0
        self.recent_reads = 0

    def listed(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[MemoryAtom]:
        self.listed_reads += 1
        return super().listed(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)

    def recent(
        self,
        session_id: str,
        limit: int,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[MemoryEntry]:
        self.recent_reads += 1
        return super().recent(session_id, limit, team_id=team_id, agent_id=agent_id, user_id=user_id)


class CacheTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        self.store = CountingMemoryStore(self.directory)
        self.addCleanup(self.store.close)


class CachedReadTest(CacheTestCase):
    def test_repeated_searches_read_and_tokenize_the_scope_once(self):
        self.store.append("cache-hit", "gradient brushes for posters", at=STAMP)
        first = search("cache-hit", "gradient brushes", store=self.store)
        with mock.patch.object(lexicon, "content_tokens", wraps=lexicon.content_tokens) as tokenized:
            second = search("cache-hit", "gradient brushes", store=self.store)
            third = search("cache-hit", "gradient brushes", max_candidates=1, store=self.store)

        self.assertEqual(self.store.recent_reads, 1)
        self.assertEqual(second, first)
        self.assertEqual(third, first)
        document_texts = [item.args[0] for item in tokenized.call_args_list if item.args[0] != "gradient brushes"]
        self.assertEqual(document_texts, [])

    def test_repeated_atom_searches_read_the_scope_once(self):
        atom_store.put(atom("cache-atoms-hit", "a-1", "gradient brushes for posters"), store=self.store)

        first = search("cache-atoms-hit", "gradient brushes", store=self.store)
        second = search("cache-atoms-hit", "gradient brushes", store=self.store)

        self.assertEqual(self.store.listed_reads, 1)
        self.assertEqual(second, first)


class RefreshTest(CacheTestCase):
    def test_message_writes_refresh_the_cached_corpus(self):
        self.assertEqual(search("cache-messages", "muted palettes", store=self.store), [])

        self.store.append("cache-messages", "muted palettes for editors", at=STAMP)

        hits = search("cache-messages", "muted palettes", store=self.store)
        self.assertEqual([hit[0].message_id for hit in hits], ["m00001"])

    def test_atom_writes_switch_recall_from_messages_to_atoms(self):
        self.store.append("cache-atoms", "gradient brushes for posters", at=STAMP)
        before = search("cache-atoms", "gradient brushes", store=self.store)
        self.assertIsInstance(before[0][0], MemoryEntry)

        atom_store.put(atom("cache-atoms", "a-1", "gradient brushes for posters"), store=self.store)

        after = search("cache-atoms", "gradient brushes", store=self.store)
        self.assertIsInstance(after[0][0], MemoryAtom)
        self.assertEqual([hit[0].atom_id for hit in after], ["a-1"])

        atom_store.put(atom("cache-atoms", "a-1", "muted palettes for editors"), store=self.store)

        self.assertEqual(search("cache-atoms", "gradient brushes", store=self.store), [])
        self.assertEqual([hit[0].atom_id for hit in search("cache-atoms", "muted palettes", store=self.store)], ["a-1"])

    def test_atom_consolidation_updates_refresh_the_cached_corpus(self):
        session = "cache-consolidation"
        atom_store.put(atom(session, "a-1", "gradient brushes for posters"), store=self.store)
        self.assertEqual(
            [hit[0].atom_id for hit in search(session, "gradient brushes", store=self.store)],
            ["a-1"],
        )

        apply_decision(
            session,
            atom(session, "a-1", "muted palettes for editors"),
            DedupDecision(action="update", target_ids=("a-1",), content="muted palettes for editors"),
            now=STAMP,
            store=self.store,
        )

        self.assertEqual(search(session, "gradient brushes", store=self.store), [])
        self.assertEqual(
            [hit[0].atom_id for hit in search(session, "muted palettes", store=self.store)],
            ["a-1"],
        )

    def test_another_store_writing_messages_refreshes_the_corpus(self):
        self.assertEqual(search("cache-external", "muted palettes", store=self.store), [])

        other = open_store(self.directory)
        self.addCleanup(other.close)
        other.append("cache-external", "muted palettes for editors", at=STAMP)

        hits = search("cache-external", "muted palettes", store=self.store)
        self.assertEqual([hit[0].message_id for hit in hits], ["m00001"])
        self.assertEqual(self.store.recent_reads, 2)

    def test_another_store_writing_atoms_refreshes_the_corpus(self):
        self.store.append("cache-external-atoms", "gradient brushes for posters", at=STAMP)
        self.assertIsInstance(
            search("cache-external-atoms", "gradient brushes", store=self.store)[0][0],
            MemoryEntry,
        )

        other = open_store(self.directory)
        self.addCleanup(other.close)
        atom_store.put(atom("cache-external-atoms", "a-9", "gradient brushes for poster layouts"), store=other)

        hits = search("cache-external-atoms", "gradient brushes", store=self.store)
        self.assertEqual([hit[0].atom_id for hit in hits], ["a-9"])

    def test_retention_drops_refresh_the_cached_corpus(self):
        self.store.append("cache-retention", "muted palettes for editors", at=STAMP)
        self.assertEqual(
            [hit[0].message_id for hit in search("cache-retention", "muted palettes", store=self.store)],
            ["m00001"],
        )

        self.assertTrue(self.store.drop_older_than("cache-retention", STAMP + timedelta(days=1)))

        self.assertEqual(search("cache-retention", "muted palettes", store=self.store), [])

    def test_purged_sessions_do_not_resurrect_the_cached_corpus(self):
        self.store.append("cache-purge", "muted palettes for editors", at=STAMP)
        self.assertEqual(
            [hit[0].message_id for hit in search("cache-purge", "muted palettes", store=self.store)],
            ["m00001"],
        )

        self.store.purge_session("cache-purge")

        self.assertEqual(search("cache-purge", "muted palettes", store=self.store), [])

    def test_rehydrated_shards_refresh_an_emptied_corpus(self):
        self.store.append("cache-rehydrate", "muted palettes for editors", at=STAMP)
        self.assertEqual(
            [hit[0].message_id for hit in search("cache-rehydrate", "muted palettes", store=self.store)],
            ["m00001"],
        )

        self.store.purge_session("cache-rehydrate", keep_assets=True)
        self.assertEqual(search("cache-rehydrate", "muted palettes", store=self.store), [])

        reopened = open_store(self.directory)
        self.addCleanup(reopened.close)

        hits = search("cache-rehydrate", "muted palettes", store=self.store)
        self.assertEqual([hit[0].message_id for hit in hits], ["m00001"])


class ScopeIsolationTest(CacheTestCase):
    def test_scopes_keep_independent_corpora(self):
        self.store.append("scope-a", "muted palettes for editors", at=STAMP, team_id="alpha")
        self.store.append("scope-b", "gradient brushes for posters", at=STAMP)

        alpha = search("scope-a", "muted palettes", store=self.store, team_id="alpha")
        alpha_again = search("scope-a", "muted palettes", store=self.store, team_id="alpha")
        beta_team = search("scope-a", "muted palettes", store=self.store, team_id="beta")
        other_session = search("scope-b", "muted palettes", store=self.store)

        self.assertEqual([hit[0].message_id for hit in alpha], ["m00001"])
        self.assertEqual(alpha_again, alpha)
        self.assertEqual(beta_team, [])
        self.assertEqual(other_session, [])

        self.store.append("scope-a", "gradient brushes for posters", at=STAMP, team_id="alpha", user_id="u2")

        self.assertEqual(
            [hit[0].message_id for hit in search("scope-a", "gradient brushes", store=self.store, team_id="alpha", user_id="u2")],
            ["m00001"],
        )
        self.assertEqual(
            [hit[0].message_id for hit in search("scope-a", "muted palettes", store=self.store, team_id="alpha")],
            ["m00001"],
        )
        self.assertEqual(search("scope-a", "gradient brushes", store=self.store, team_id="alpha"), [])


class EquivalenceTest(CacheTestCase):
    CONTENT = (
        "gradient brushes for posters",
        "muted palettes for editors",
        "warm spotlight studies",
    )

    def test_cached_store_results_match_the_uncached_in_memory_path(self):
        for text in self.CONTENT:
            self.store.append("equivalence-store", text, at=STAMP)
            append("equivalence-memory", text, at=STAMP)
        embedder = FakeEmbedder()
        cases = (
            ("bm25", {"strategy": RecallStrategy.BM25}),
            ("vector-fallback", {"strategy": RecallStrategy.VECTOR}),
            ("hybrid-fallback", {"strategy": RecallStrategy.HYBRID}),
            ("vector-embedder", {"strategy": RecallStrategy.VECTOR, "embedder": embedder}),
            ("hybrid-embedder", {"strategy": RecallStrategy.HYBRID, "embedder": embedder}),
            ("hybrid-capped", {"strategy": RecallStrategy.HYBRID, "max_candidates": 2, "top_k": 1}),
            ("hybrid-budgeted", {"strategy": RecallStrategy.HYBRID, "min_score": 0.6, "char_budget": 20}),
        )
        for name, options in cases:
            with self.subTest(case=name):
                cached_hits = search("equivalence-store", "gradient brushes", store=self.store, **options)
                direct_hits = search("equivalence-memory", "gradient brushes", **options)
                self.assertEqual(
                    [(hit[0].message_id, hit[1]) for hit in cached_hits],
                    [(hit[0].message_id, hit[1]) for hit in direct_hits],
                )

    def test_cached_atom_results_match_the_uncached_in_memory_path(self):
        for index, text in enumerate(self.CONTENT):
            atom_store.put(atom("equivalence-atoms-store", f"a-{index}", text), store=self.store)
            atom_store.put(atom("equivalence-atoms-memory", f"a-{index}", text))
        embedder = FakeEmbedder()
        for name, options in (
            ("bm25", {"strategy": RecallStrategy.BM25}),
            ("vector-fallback", {"strategy": RecallStrategy.VECTOR}),
            ("hybrid-embedder", {"strategy": RecallStrategy.HYBRID, "embedder": embedder}),
        ):
            with self.subTest(case=name):
                cached_hits = search("equivalence-atoms-store", "gradient brushes", store=self.store, **options)
                direct_hits = search("equivalence-atoms-memory", "gradient brushes", **options)
                self.assertEqual(
                    [(hit[0].atom_id, hit[1]) for hit in cached_hits],
                    [(hit[0].atom_id, hit[1]) for hit in direct_hits],
                )


class ConcurrencyTest(CacheTestCase):
    def test_concurrent_searches_share_the_cached_corpus(self):
        self.store.append("cache-concurrent", "gradient brushes for posters", at=STAMP)
        expected = search("cache-concurrent", "gradient brushes", store=self.store)

        with ThreadPoolExecutor(max_workers=4) as pool:
            results = list(
                pool.map(lambda _: search("cache-concurrent", "gradient brushes", store=self.store), range(16))
            )

        self.assertEqual(self.store.recent_reads, 1)
        self.assertEqual(
            {tuple((hit[0].message_id, hit[1]) for hit in hits) for hits in results},
            {tuple((hit[0].message_id, hit[1]) for hit in expected)},
        )

    def test_concurrent_cold_searches_return_consistent_results(self):
        self.store.append("cache-concurrent-cold", "gradient brushes for posters", at=STAMP)

        with ThreadPoolExecutor(max_workers=4) as pool:
            results = list(
                pool.map(lambda _: search("cache-concurrent-cold", "gradient brushes", store=self.store), range(8))
            )

        self.assertEqual(
            {tuple((hit[0].message_id, hit[1]) for hit in hits) for hits in results},
            {tuple(("m00001", score) for _document, score in results[0])},
        )
        self.assertEqual(len(results[0]), 1)


if __name__ == "__main__":
    unittest.main()
