"""Wiring checks for the memory management, recall, and citation HTTP faces."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient

from config.api import API_PREFIX
from entry import main as entry_main
from knowledge import service as knowledge_service
from write.atoms import MemoryAtom
from write.persistence import MemoryStore, open_store

STAMP = datetime(2026, 4, 1, 9, 0, tzinfo=UTC)


class MemoryRouteTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)
        self._previous_store = entry_main._memory_store
        entry_main._memory_store = self.store
        self.addCleanup(self._restore_store)
        embedder = patch.object(entry_main, "_configured_embedder", lambda: None)
        embedder.start()
        self.addCleanup(embedder.stop)
        self.client = TestClient(entry_main.app)
        self.addCleanup(self.client.close)

    def _restore_store(self):
        entry_main._memory_store = self._previous_store

    def store_atom(self, session="s1"):
        self.store.put(
            MemoryAtom(
                atom_id="a-1",
                session_id=session,
                kind="episodic",
                content="gradient brushes for poster work",
                priority=70,
                scene_name="studio",
                source_message_ids=("src-a-1",),
                timestamps=(STAMP.isoformat(),),
                version=1,
                created_at=STAMP,
                updated_at=STAMP,
            )
        )


class SessionReadRouteTest(MemoryRouteTestCase):
    def test_atoms_route_lists_the_scoped_session(self):
        self.store_atom()

        response = self.client.get(f"{API_PREFIX}/memory/sessions/s1/atoms")

        self.assertEqual(response.status_code, 200)
        atoms = response.json()["data"]["atoms"]
        self.assertEqual([atom["atomId"] for atom in atoms], ["a-1"])
        self.assertEqual(atoms[0]["content"], "gradient brushes for poster work")


class CitationRouteTest(MemoryRouteTestCase):
    def test_citations_route_fuses_memory_and_knowledge_hits(self):
        self.store_atom()
        knowledge_service.ingest(
            self.store,
            "poster-playbook",
            "# Poster playbook\nUse gradient brushes for every poster work stream",
            now=STAMP,
        )

        response = self.client.get(
            f"{API_PREFIX}/memory/citations",
            params={"q": "gradient brushes", "session_id": "s1"},
        )

        self.assertEqual(response.status_code, 200)
        data = response.json()["data"]
        by_source = {citation["source"]: citation for citation in data["citations"]}
        self.assertEqual(set(by_source), {"memory", "knowledge"})
        self.assertEqual(by_source["memory"]["reference"], "memory://atoms/a-1")
        self.assertEqual(by_source["knowledge"]["reference"], "knowledge://pages/poster-playbook")
        self.assertEqual(by_source["knowledge"]["title"], "Poster playbook")
        self.assertEqual(data["topScore"], data["citations"][0]["score"])

    def test_citations_route_can_exclude_the_knowledge_base(self):
        self.store_atom()
        knowledge_service.ingest(self.store, "poster-playbook", "# Poster playbook\ngradient brushes", now=STAMP)

        response = self.client.get(
            f"{API_PREFIX}/memory/citations",
            params={"q": "gradient brushes", "session_id": "s1", "includeKnowledge": "false"},
        )

        self.assertEqual(response.status_code, 200)
        self.assertEqual(
            [citation["source"] for citation in response.json()["data"]["citations"]],
            ["memory"],
        )


class RecallTimeoutRouteTest(MemoryRouteTestCase):
    def test_recall_route_forwards_the_timeout_budget(self):
        self.store_atom()

        with patch.object(entry_main, "search", wraps=entry_main.search) as forwarded:
            response = self.client.get(
                f"{API_PREFIX}/memory/recall",
                params={"q": "gradient brushes", "timeoutMs": 250},
            )

        self.assertEqual(response.status_code, 200)
        self.assertAlmostEqual(forwarded.call_args.kwargs["timeout_seconds"], 0.25)


class RecallSearchBudgetRouteTest(MemoryRouteTestCase):
    def test_recall_route_defaults_to_the_turn_search_budget(self):
        self.store_atom()

        with patch.object(entry_main, "search", wraps=entry_main.search) as forwarded:
            response = self.client.get(f"{API_PREFIX}/memory/recall", params={"q": "gradient brushes"})

        self.assertEqual(response.status_code, 200)
        kwargs = forwarded.call_args.kwargs
        self.assertEqual(kwargs["budget"].max_searches, entry_main.DEFAULT_MAX_SEARCHES)
        self.assertIsNone(kwargs["char_budget"])

    def test_recall_route_forwards_the_budget_and_char_budget(self):
        self.store_atom()

        with patch.object(entry_main, "search", wraps=entry_main.search) as forwarded:
            response = self.client.get(
                f"{API_PREFIX}/memory/recall",
                params={"q": "gradient brushes", "budget": 2, "charBudget": 80},
            )

        self.assertEqual(response.status_code, 200)
        kwargs = forwarded.call_args.kwargs
        self.assertEqual(kwargs["budget"].max_searches, 2)
        self.assertEqual(kwargs["char_budget"], 80)

    def test_an_exhausted_budget_stops_further_session_searches(self):
        self.store_atom("s1")
        self.store_atom("s2")

        with_budget = self.client.get(
            f"{API_PREFIX}/memory/recall", params={"q": "gradient brushes", "budget": 1}
        )
        without_limits = self.client.get(
            f"{API_PREFIX}/memory/recall", params={"q": "gradient brushes", "budget": 2}
        )

        self.assertEqual(with_budget.status_code, 200)
        self.assertEqual(
            {hit["sessionId"] for hit in with_budget.json()["data"]["hits"]}, {"s1"}
        )
        self.assertEqual(
            {hit["sessionId"] for hit in without_limits.json()["data"]["hits"]}, {"s1", "s2"}
        )

    def test_recall_route_rejects_negative_timeouts(self):
        response = self.client.get(
            f"{API_PREFIX}/memory/recall",
            params={"q": "gradient brushes", "timeoutMs": -1},
        )

        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["code"], "INVALID_REQUEST")


if __name__ == "__main__":
    unittest.main()
