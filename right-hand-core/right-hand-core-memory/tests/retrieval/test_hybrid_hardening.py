"""Behavior checks for recall strategies, real-vector ranking, soft deadlines, and candidate caps."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from retrieval.embedder import MemoryRecallError
from retrieval.hybrid import RecallStrategy, search
from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.persistence import open_store

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)

VECTORS = {
    "gradient brushes": [1.0, 0.0],
    "gradient brushes for posters": [0.0, 1.0],
    "warm palettes for editors": [1.0, 0.2],
    "budget spreadsheet": [0.0, 1.0],
}


def store_atom(session, atom_id, content, *, priority=70):
    atom_store.put(
        MemoryAtom(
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
    )


class FakeEmbedder:
    def __init__(self):
        self.batches: list[list[str]] = []

    def __call__(self, texts):
        self.batches.append(list(texts))
        return [VECTORS[text] for text in texts]


class StrategyTest(unittest.TestCase):
    def setUp(self):
        self.session = "hybrid-strategy"
        store_atom(self.session, "a-keyword", "gradient brushes for posters")
        store_atom(self.session, "a-vector", "warm palettes for editors")

    def test_bm25_strategy_ranks_keyword_matches_only(self):
        hits = search(self.session, "gradient brushes", strategy=RecallStrategy.BM25, embedder=FakeEmbedder())

        self.assertEqual([hit[0].atom_id for hit in hits], ["a-keyword"])

    def test_vector_strategy_uses_real_embedding_similarity(self):
        hits = search(self.session, "gradient brushes", strategy="vector", embedder=FakeEmbedder())

        self.assertEqual([hit[0].atom_id for hit in hits], ["a-vector"])

    def test_hybrid_strategy_fuses_keyword_and_vector_results(self):
        hits = search(self.session, "gradient brushes", embedder=FakeEmbedder())

        self.assertEqual({hit[0].atom_id for hit in hits}, {"a-keyword", "a-vector"})


class EmbedderBatchingTest(unittest.TestCase):
    def test_embedder_receives_the_query_and_all_documents_in_one_batch(self):
        session = "hybrid-batch"
        store_atom(session, "a-1", "gradient brushes for posters")
        embedder = FakeEmbedder()

        search(session, "gradient brushes", embedder=embedder)

        self.assertEqual(embedder.batches, [["gradient brushes", "gradient brushes for posters"]])

    def test_mismatched_embedding_counts_raise_the_recall_error(self):
        session = "hybrid-mismatch"
        store_atom(session, "a-1", "gradient brushes for posters")

        with self.assertRaises(MemoryRecallError) as raised:
            search(session, "gradient brushes", embedder=lambda texts: [[1.0, 0.0]])

        self.assertEqual(raised.exception.code, "20001")

    def test_embedding_dimension_drift_raises_the_recall_error(self):
        session = "hybrid-dimension"
        store_atom(session, "a-1", "gradient brushes for posters")

        with self.assertRaises(MemoryRecallError) as raised:
            search(session, "gradient brushes", embedder=lambda texts: [[1.0, 0.0]] + [[1.0] for _ in texts[1:]])

        self.assertEqual(raised.exception.code, "20001")


class DeadlineTest(unittest.TestCase):
    def setUp(self):
        self.session = "hybrid-deadline"
        store_atom(self.session, "a-1", "gradient brushes for posters")

    def test_timeout_raises_the_recall_error_when_the_soft_budget_is_spent(self):
        ticks = iter([0.0, 100.0, 200.0])

        with self.assertRaises(MemoryRecallError) as raised:
            search(self.session, "gradient brushes", timeout_seconds=1.0, clock=lambda: next(ticks))

        self.assertEqual(raised.exception.code, "20001")

    def test_without_a_timeout_the_clock_is_not_consulted(self):
        def clock():
            raise AssertionError("clock must not be consulted without a timeout")

        self.assertTrue(search(self.session, "gradient brushes", clock=clock))

    def test_non_positive_timeout_and_candidate_cap_are_rejected(self):
        with self.assertRaises(ValueError):
            search(self.session, "gradient brushes", timeout_seconds=0)
        with self.assertRaises(ValueError):
            search(self.session, "gradient brushes", max_candidates=0)


class CandidateCapTest(unittest.TestCase):
    def test_max_candidates_limits_the_scanned_documents(self):
        session = "hybrid-candidates"
        for index in range(3):
            store_atom(session, f"a-{index}", f"gradient brush study number {index}")

        hits = search(session, "gradient brush", max_candidates=1)

        self.assertEqual([hit[0].atom_id for hit in hits], ["a-0"])


class StoreBackedSearchTest(unittest.TestCase):
    def test_search_reads_the_durable_store_within_the_requested_scope(self):
        with tempfile.TemporaryDirectory() as directory:
            store = open_store(Path(directory))
            self.addCleanup(store.close)
            atom_store.put(
                MemoryAtom(
                    atom_id="a-1",
                    session_id="hybrid-store",
                    kind="episodic",
                    content="gradient brushes for posters",
                    priority=70,
                    scene_name="studio",
                    source_message_ids=("src-a-1",),
                    timestamps=(STAMP.isoformat(),),
                    version=1,
                    created_at=STAMP,
                    updated_at=STAMP,
                ),
                store=store,
                team_id="alpha",
            )

            alpha_hits = search("hybrid-store", "gradient brushes", store=store, team_id="alpha")
            beta_hits = search("hybrid-store", "gradient brushes", store=store, team_id="beta")

        self.assertEqual([hit[0].atom_id for hit in alpha_hits], ["a-1"])
        self.assertEqual(beta_hits, [])


if __name__ == "__main__":
    unittest.main()
