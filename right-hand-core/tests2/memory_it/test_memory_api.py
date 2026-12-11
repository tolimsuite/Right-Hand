"""Behavior checks for the /v1/memory management API against a temporary memory directory."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from fastapi.testclient import TestClient

from config.settings import Settings
from entry import main
from retrieval.metrics import RecallMetrics
from write import atoms as memory_atoms
from write import persona as memory_persona
from write import scenes as memory_scenes
from write.atoms import MemoryAtom
from write.persistence import MemoryStore

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def atom(session_id, atom_id, content, *, kind="episodic", priority=72, scene="studio"):
    return MemoryAtom(
        atom_id=atom_id,
        session_id=session_id,
        kind=kind,
        content=content,
        priority=priority,
        scene_name=scene,
        source_message_ids=(f"src-{atom_id}",),
        timestamps=(STAMP.isoformat(),),
        version=1,
        created_at=STAMP,
        updated_at=STAMP,
    )


class MemoryApiTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        previous_settings = main._settings
        previous_store = main._memory_store
        previous_metrics = main._recall_metrics
        main._settings = Settings(memory_dir=str(self.directory))
        main._memory_store = None
        main._recall_metrics = RecallMetrics()
        self.store: MemoryStore = main.memory_store()

        def restore():
            main._settings = previous_settings
            main._memory_store = previous_store
            main._recall_metrics = previous_metrics

        self.addCleanup(restore)
        self.addCleanup(self.store.close)

    def client(self) -> TestClient:
        return TestClient(main.app)

    def seed(
        self,
        session_id="s1",
        atom_id="a-1",
        content="gradient brushes for posters",
        *,
        kind="episodic",
        priority=72,
        **scope,
    ):
        record = atom(session_id, atom_id, content, kind=kind, priority=priority)
        memory_atoms.put(record, store=self.store, **scope)

    def test_atoms_endpoint_returns_the_envelope_and_views(self):
        self.seed()
        with self.client() as client:
            response = client.get("/v1/memory/sessions/s1/atoms")

        body = response.json()

        self.assertEqual(response.status_code, 200)
        self.assertEqual(body["code"], "OK")
        self.assertEqual(len(body["data"]["atoms"]), 1)
        self.assertEqual(body["data"]["atoms"][0]["atomId"], "a-1")
        self.assertEqual(body["data"]["atoms"][0]["sceneName"], "studio")

    def test_unknown_sessions_return_empty_collections(self):
        with self.client() as client:
            atoms = client.get("/v1/memory/sessions/missing/atoms")
            scenes = client.get("/v1/memory/sessions/missing/scenes")
            persona = client.get("/v1/memory/sessions/missing/persona")

        self.assertEqual(atoms.json()["data"]["atoms"], [])
        self.assertEqual(scenes.json()["data"]["scenes"], [])
        self.assertIsNone(persona.json()["data"]["persona"])

    def test_reads_honor_header_and_query_isolation(self):
        self.seed(team_id="alpha")
        with self.client() as client:
            hidden = client.get("/v1/memory/sessions/s1/atoms")
            by_header = client.get("/v1/memory/sessions/s1/atoms", headers={"X-Team-Id": "alpha"})
            by_query = client.get("/v1/memory/sessions/s1/atoms", params={"team_id": "alpha"})

        self.assertEqual(hidden.json()["data"]["atoms"], [])
        self.assertEqual(len(by_header.json()["data"]["atoms"]), 1)
        self.assertEqual(len(by_query.json()["data"]["atoms"]), 1)

    def test_scenes_and_persona_endpoints_expose_derived_documents(self):
        self.seed()
        self.seed(atom_id="a-pref", content="I prefer muted palettes", kind="persona", priority=82)
        memory_scenes.rebuild_scenes("s1", now=STAMP, store=self.store)
        memory_persona.rebuild_persona("s1", now=STAMP, store=self.store)
        with self.client() as client:
            scenes = client.get("/v1/memory/sessions/s1/scenes")
            persona = client.get("/v1/memory/sessions/s1/persona")

        scene_view = scenes.json()["data"]["scenes"][0]
        persona_view = persona.json()["data"]["persona"]
        self.assertEqual(scene_view["path"], "scenes/studio.md")
        self.assertEqual(len(scene_view["atomVersions"]), 2)
        self.assertEqual(persona_view["sessionId"], "s1")
        self.assertIn("muted palettes", persona_view["content"])
        self.assertEqual(persona_view["version"], 1)

    def test_doc_endpoint_round_trips_with_cas_protection(self):
        with self.client() as client:
            empty = client.get("/v1/memory/sessions/s1/doc")
            first = client.put(
                "/v1/memory/sessions/s1/doc",
                json={"content": "gradient palette notes", "expectedRevision": 0},
            )
            stale = client.put(
                "/v1/memory/sessions/s1/doc",
                json={"content": "stale overwrite", "expectedRevision": 0},
            )
            second = client.put(
                "/v1/memory/sessions/s1/doc",
                json={"content": "gradient palette notes; muted export", "expectedRevision": 1},
            )
            stored = client.get("/v1/memory/sessions/s1/doc")

        self.assertEqual(empty.json()["data"], {"content": "", "revision": 0})
        self.assertEqual(first.json()["data"]["revision"], 1)
        self.assertEqual(stale.status_code, 409)
        self.assertEqual(stale.json()["code"], "20002")
        self.assertEqual(second.json()["data"]["revision"], 2)
        self.assertEqual(stored.json()["data"]["content"], "gradient palette notes; muted export")

    def test_purge_endpoint_removes_rows_and_optional_shards(self):
        self.store.append("purged", "gradient brushes for posters", at=STAMP)
        self.seed(session_id="purged")
        with self.client() as client:
            response = client.delete("/v1/memory/sessions/purged")

        data = response.json()["data"]
        self.assertEqual(data["messages"], 1)
        self.assertEqual(data["atoms"], 1)
        self.assertEqual(data["shardsRemoved"], 1)
        self.assertEqual(self.store.atom_count("purged"), 0)

    def test_purge_with_keep_assets_preserves_raw_shards(self):
        self.store.append("assets", "gradient brushes for posters", at=STAMP)
        with self.client() as client:
            response = client.delete("/v1/memory/sessions/assets", params={"keepAssets": "true"})

        self.assertEqual(response.json()["data"]["shardsRemoved"], 0)
        self.assertEqual(len(list((self.directory / "l0").glob("*.jsonl"))), 1)
        self.assertEqual(self.store.count("assets"), 0)

    def test_recall_endpoint_returns_ranked_hits_and_records_metrics(self):
        self.seed()
        with self.client() as client:
            response = client.get("/v1/memory/recall", params={"q": "gradient brushes"})
            metrics = client.get("/v1/memory/metrics")

        body = response.json()["data"]
        recorded = metrics.json()["data"]
        self.assertEqual(len(body["hits"]), 1)
        self.assertEqual(body["hits"][0]["id"], "a-1")
        self.assertEqual(body["hits"][0]["kind"], "atom")
        self.assertGreater(body["topScore"], 0.0)
        self.assertEqual(recorded["recall_hit_count"], 1)
        self.assertAlmostEqual(recorded["top_score"], body["topScore"])
        self.assertGreaterEqual(recorded["latency_ms"], 0.0)

    def test_recall_filters_by_session_and_respects_top_k(self):
        self.seed(session_id="one", atom_id="a-1", content="gradient brushes for posters")
        self.seed(session_id="two", atom_id="a-2", content="gradient brushes for covers")
        with self.client() as client:
            narrowed = client.get("/v1/memory/recall", params={"q": "gradient brushes", "session_id": "two"})
            capped = client.get("/v1/memory/recall", params={"q": "gradient brushes", "topK": 1})

        self.assertEqual([hit["sessionId"] for hit in narrowed.json()["data"]["hits"]], ["two"])
        self.assertEqual(len(capped.json()["data"]["hits"]), 1)

    def test_recall_strategy_and_validation(self):
        self.seed()
        with self.client() as client:
            bm25 = client.get("/v1/memory/recall", params={"q": "gradient brushes", "strategy": "bm25"})
            invalid = client.get("/v1/memory/recall", params={"q": "gradient brushes", "topK": 0})
            empty_query = client.get("/v1/memory/recall")

        self.assertEqual(bm25.status_code, 200)
        self.assertEqual(invalid.status_code, 422)
        self.assertEqual(empty_query.status_code, 422)

    def test_metrics_start_at_zero_for_a_fresh_process_window(self):
        with self.client() as client:
            metrics = client.get("/v1/memory/metrics")

        self.assertEqual(
            metrics.json()["data"],
            {"recall_hit_count": 0, "top_score": 0.0, "latency_ms": 0.0},
        )


if __name__ == "__main__":
    unittest.main()
