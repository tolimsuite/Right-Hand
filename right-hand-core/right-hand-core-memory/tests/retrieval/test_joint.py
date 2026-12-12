"""Behavior checks for fused memory and knowledge recall with source citations."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from knowledge import service as knowledge_service
from retrieval.embedder import MemoryRecallError
from retrieval.joint import (
    MAX_CITATION_CHARS,
    RecallCitation,
    fuse_citations,
    recall_with_knowledge,
)
from write.atoms import MemoryAtom
from write.persistence import MemoryStore, open_store

STAMP = datetime(2026, 4, 1, 9, 0, tzinfo=UTC)


def store_atom(store, session, atom_id, content, *, kind="episodic", priority=70, version=1, team_id="*"):
    store.put(
        MemoryAtom(
            atom_id=atom_id,
            session_id=session,
            kind=kind,
            content=content,
            priority=priority,
            scene_name="studio",
            source_message_ids=(f"src-{atom_id}",),
            timestamps=(STAMP.isoformat(),),
            version=version,
            created_at=STAMP,
            updated_at=STAMP,
        ),
        team_id=team_id,
    )


class JointRecallTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)


class JointRecallTest(JointRecallTestCase):
    def test_memory_and_knowledge_hits_are_fused_with_citations(self):
        store_atom(self.store, "s1", "a-1", "gradient brushes for poster work", version=2)
        knowledge_service.ingest(
            self.store,
            "poster-playbook",
            "# Poster playbook\nUse gradient brushes for every poster work stream",
            now=STAMP,
        )

        citations = recall_with_knowledge(("s1",), "gradient brushes", store=self.store)

        by_source = {citation.source: citation for citation in citations}
        self.assertEqual(set(by_source), {"memory", "knowledge"})
        memory = by_source["memory"]
        self.assertEqual(memory.reference, "memory://atoms/a-1")
        self.assertEqual(memory.identifier, "a-1")
        self.assertEqual(memory.kind, "episodic")
        self.assertEqual(memory.session_id, "s1")
        self.assertEqual(memory.revision, 2)
        knowledge = by_source["knowledge"]
        self.assertEqual(knowledge.reference, "knowledge://pages/poster-playbook")
        self.assertEqual(knowledge.title, "Poster playbook")
        self.assertEqual(knowledge.kind, "page")
        self.assertEqual(knowledge.revision, 1)
        scores = [citation.score for citation in citations]
        self.assertEqual(scores, sorted(scores, reverse=True))

    def test_include_knowledge_false_returns_memory_only(self):
        store_atom(self.store, "s1", "a-1", "gradient brushes for poster work")
        knowledge_service.ingest(self.store, "poster-playbook", "# Poster playbook\ngradient brushes", now=STAMP)

        citations = recall_with_knowledge(("s1",), "gradient brushes", include_knowledge=False, store=self.store)

        self.assertEqual([citation.source for citation in citations], ["memory"])

    def test_knowledge_and_memory_stay_inside_the_requested_scope(self):
        store_atom(self.store, "s1", "a-1", "gradient brushes for poster work", team_id="alpha")
        knowledge_service.ingest(
            self.store, "poster-playbook", "# Poster playbook\ngradient brushes", now=STAMP, team_id="alpha"
        )

        alpha = recall_with_knowledge(("s1",), "gradient brushes", store=self.store, team_id="alpha")
        beta = recall_with_knowledge(("s1",), "gradient brushes", store=self.store, team_id="beta")

        self.assertEqual({citation.source for citation in alpha}, {"memory", "knowledge"})
        self.assertEqual(beta, [])

    def test_each_session_contributes_its_own_memory_citations(self):
        store_atom(self.store, "s1", "a-1", "gradient brushes for poster work")
        store_atom(self.store, "s2", "a-2", "gradient brushes for banner work")

        citations = recall_with_knowledge(("s1", "s2"), "gradient brushes", include_knowledge=False, store=self.store)

        self.assertEqual({citation.session_id for citation in citations}, {"s1", "s2"})

    def test_citation_text_is_clipped_to_the_snippet_budget(self):
        store_atom(self.store, "s1", "a-1", "gradient brushes " * 80)
        knowledge_service.ingest(
            self.store, "poster-playbook", "# Poster playbook\n" + "gradient brushes " * 80, now=STAMP
        )

        citations = recall_with_knowledge(("s1",), "gradient brushes", store=self.store)

        self.assertTrue(citations)
        for citation in citations:
            self.assertLessEqual(len(citation.text), MAX_CITATION_CHARS)
            self.assertTrue(citation.text.endswith("…"))

    def test_empty_matches_and_zero_top_k_return_no_citations(self):
        self.assertEqual(recall_with_knowledge(("missing",), "gradient brushes", store=self.store), [])
        store_atom(self.store, "s1", "a-1", "gradient brushes for poster work")
        knowledge_service.ingest(self.store, "poster-playbook", "# Poster playbook\ngradient brushes", now=STAMP)

        self.assertEqual(recall_with_knowledge(("s1",), "gradient brushes", top_k=0, store=self.store), [])

    def test_timeout_raises_the_recall_error(self):
        store_atom(self.store, "s1", "a-1", "gradient brushes for poster work")
        ticks = iter([0.0, 100.0, 200.0])

        with self.assertRaises(MemoryRecallError):
            recall_with_knowledge(
                ("s1",),
                "gradient brushes",
                timeout_seconds=1.0,
                clock=lambda: next(ticks),
                store=self.store,
            )


class FuseCitationsTest(unittest.TestCase):
    def citation(self, reference, score, source="memory", kind="episodic"):
        return RecallCitation(
            source=source,
            identifier=reference,
            reference=reference,
            text=reference,
            score=score,
            kind=kind,
        )

    def test_reciprocal_rank_scores_sum_across_rankings_and_references_stay_unique(self):
        memory = [self.citation("memory://atoms/a-1", 0.9), self.citation("memory://atoms/a-2", 0.5)]
        knowledge = [self.citation("knowledge://pages/p", 0.8, source="knowledge", kind="page")]

        fused = fuse_citations([memory, knowledge])

        self.assertEqual(
            [citation.reference for citation in fused],
            ["memory://atoms/a-1", "knowledge://pages/p", "memory://atoms/a-2"],
        )
        self.assertAlmostEqual(fused[0].score, 1 / 61)
        self.assertAlmostEqual(fused[1].score, 1 / 61)
        self.assertAlmostEqual(fused[2].score, 1 / 62)

    def test_limit_truncates_the_fused_order(self):
        fused = fuse_citations([[self.citation("memory://atoms/a-1", 0.9)]], limit=0)

        self.assertEqual(fused, [])


if __name__ == "__main__":
    unittest.main()
