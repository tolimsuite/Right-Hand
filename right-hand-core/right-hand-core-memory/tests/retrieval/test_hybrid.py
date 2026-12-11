"""Behavior checks for hybrid recall, fusion order, thresholds, and budgets."""

import unittest
from datetime import UTC, datetime

from retrieval.budget import TurnSearchBudget
from retrieval.hybrid import fuse_rankings, search
from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.store import MemoryEntry, append

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def store_atom(session, atom_id, content, *, kind="episodic", priority=70):
    atom_store.put(
        MemoryAtom(
            atom_id=atom_id,
            session_id=session,
            kind=kind,
            content=content,
            priority=priority,
            scene_name="recall",
            source_message_ids=(f"src-{atom_id}",),
            timestamps=(STAMP.isoformat(),),
            version=1,
            created_at=STAMP,
            updated_at=STAMP,
        )
    )


def entry(message, message_id):
    return MemoryEntry(message=message, at=STAMP, priority=50, message_id=message_id)


class SearchTest(unittest.TestCase):
    def test_search_falls_back_to_l0_entries_until_atoms_exist(self):
        session = "recall-l0"
        append(session, "gradient brush guidance for posters", at=STAMP)

        hits = search(session, "gradient brush")

        self.assertEqual(len(hits), 1)
        self.assertIsInstance(hits[0][0], MemoryEntry)
        self.assertGreaterEqual(hits[0][1], 0.3)

    def test_search_serves_atoms_before_l0_messages(self):
        session = "recall-atoms"
        store_atom(session, "a-1", "gradient brush guidance for posters")
        append(session, "gradient brush guidance for posters", at=STAMP)

        hits = search(session, "gradient brush")

        self.assertIsInstance(hits[0][0], MemoryAtom)
        self.assertEqual(hits[0][0].atom_id, "a-1")

    def test_min_score_drops_weak_matches(self):
        session = "recall-threshold"
        store_atom(session, "a-strong", "gradient brushes for poster layouts")
        store_atom(session, "a-weak", "gradient study")

        default_hits = search(session, "gradient brushes")
        strict_hits = search(session, "gradient brushes", min_score=0.75)

        self.assertEqual({hit[0].atom_id for hit in default_hits}, {"a-strong", "a-weak"})
        self.assertEqual([hit[0].atom_id for hit in strict_hits], ["a-strong"])

    def test_top_k_caps_the_result_length(self):
        session = "recall-topk"
        for index in range(4):
            store_atom(session, f"a-{index}", f"gradient spotlight study number {index}")

        hits = search(session, "gradient", top_k=2)

        self.assertEqual(len(hits), 2)

    def test_char_budget_keeps_the_leading_hit(self):
        session = "recall-char-budget"
        store_atom(session, "a-strong", "gradient brushes")
        store_atom(session, "a-weak", "gradient")

        hits = search(session, "gradient brushes", char_budget=5)

        self.assertEqual([hit[0].atom_id for hit in hits], ["a-strong"])

    def test_turn_budget_caps_searches_and_resets(self):
        session = "recall-turn-budget"
        store_atom(session, "a-1", "gradient brushes for posters")
        budget = TurnSearchBudget()

        for _ in range(3):
            self.assertTrue(search(session, "gradient brushes", budget=budget))
        exhausted = search(session, "gradient brushes", budget=budget)

        self.assertEqual(exhausted, [])
        self.assertEqual(budget.used, 3)
        self.assertEqual(budget.remaining, 0)

        budget.reset()

        self.assertTrue(search(session, "gradient brushes", budget=budget))
        self.assertEqual(budget.used, 1)

    def test_empty_or_unrelated_queries_return_nothing(self):
        session = "recall-empty"
        store_atom(session, "a-1", "gradient brushes for posters")

        self.assertEqual(search(session, ""), [])
        self.assertEqual(search(session, "budget spreadsheet"), [])


class FusionTest(unittest.TestCase):
    def test_shared_rank_two_document_outranks_single_list_leader(self):
        shared = entry("gradient brushes poster", "doc-a")
        keyword_leader = entry("gradient", "doc-b")
        vector_leader = entry("brushes", "doc-c")

        fused = fuse_rankings(
            [
                [(keyword_leader, 0.9), (shared, 0.5)],
                [(vector_leader, 0.9), (shared, 0.4)],
            ]
        )

        self.assertEqual(fused[0][0].message_id, "doc-a")
        self.assertEqual({hit[0].message_id for hit in fused[1:]}, {"doc-b", "doc-c"})

    def test_single_list_fusion_preserves_order_and_relevance(self):
        leader = entry("gradient brushes poster", "doc-a")
        trailer = entry("gradient", "doc-b")

        fused = fuse_rankings([[(leader, 0.9), (trailer, 0.5)]])

        self.assertEqual([hit[0].message_id for hit in fused], ["doc-a", "doc-b"])
        self.assertAlmostEqual(fused[0][1], 0.9)
        self.assertAlmostEqual(fused[1][1], 0.5)


if __name__ == "__main__":
    unittest.main()
