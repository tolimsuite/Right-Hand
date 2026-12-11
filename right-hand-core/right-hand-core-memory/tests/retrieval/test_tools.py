"""Behavior checks for the agent recall tools and their shared per-turn budget."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from retrieval.budget import TurnSearchBudget
from retrieval.tools import read_scene, search_atoms, search_scenes
from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.persistence import open_store
from write.scenes import rebuild_scenes

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def store_atom(session, atom_id, content, *, scene="studio", priority=70):
    atom_store.put(
        MemoryAtom(
            atom_id=atom_id,
            session_id=session,
            kind="episodic",
            content=content,
            priority=priority,
            scene_name=scene,
            source_message_ids=(f"src-{atom_id}",),
            timestamps=(STAMP.isoformat(),),
            version=1,
            created_at=STAMP,
            updated_at=STAMP,
        )
    )


class SearchAtomsToolTest(unittest.TestCase):
    def test_search_atoms_ranks_and_caps_atom_hits(self):
        session = "tools-atoms"
        store_atom(session, "a-strong", "gradient brushes for poster layouts")
        store_atom(session, "a-weak", "gradient study")

        top_one = search_atoms(session, "gradient brushes", top_k=1)
        top_two = search_atoms(session, "gradient brushes", top_k=2)

        self.assertEqual([hit[0].atom_id for hit in top_one], ["a-strong"])
        self.assertEqual({hit[0].atom_id for hit in top_two}, {"a-strong", "a-weak"})


class SearchScenesToolTest(unittest.TestCase):
    def test_scene_search_ranks_summaries_and_drops_unrelated_queries(self):
        session = "tools-scenes"
        store_atom(session, "a-1", "gradient brushes for poster layouts", scene="art", priority=80)
        store_atom(session, "a-2", "launch checklist for the onboarding release", scene="launch", priority=60)
        rebuild_scenes(session, now=STAMP)

        hits = search_scenes(session, "gradient brushes")
        unrelated = search_scenes(session, "budget spreadsheet")

        self.assertEqual([hit[0].scene_name for hit in hits], ["art"])
        self.assertEqual(unrelated, [])

    def test_scene_search_caps_results_at_the_requested_depth(self):
        session = "tools-scenes-depth"
        for index in range(4):
            store_atom(session, f"a-{index}", f"gradient spotlight study number {index}", scene=f"scene-{index}")
        rebuild_scenes(session, now=STAMP)

        self.assertEqual(len(search_scenes(session, "gradient")), 3)
        self.assertEqual(len(search_scenes(session, "gradient", top_k=2)), 2)


class ReadSceneToolTest(unittest.TestCase):
    def test_read_scene_resolves_names_and_readable_paths(self):
        session = "tools-read-scene"
        store_atom(session, "a-1", "gradient brushes for poster layouts", scene="art", priority=80)
        rebuild_scenes(session, now=STAMP)

        by_name = read_scene(session, "art")
        by_path = read_scene(session, "scenes/art.md")
        missing = read_scene(session, "missing")

        self.assertIsNotNone(by_name)
        self.assertEqual(by_name.path, "scenes/art.md")
        self.assertEqual(by_path, by_name)
        self.assertIsNone(missing)

    def test_read_scene_reads_from_the_durable_store(self):
        with tempfile.TemporaryDirectory() as directory:
            store = open_store(Path(directory))
            self.addCleanup(store.close)
            atom_store.put(
                MemoryAtom(
                    atom_id="a-1",
                    session_id="tools-store-scene",
                    kind="episodic",
                    content="gradient brushes for poster layouts",
                    priority=80,
                    scene_name="art",
                    source_message_ids=("src-a-1",),
                    timestamps=(STAMP.isoformat(),),
                    version=1,
                    created_at=STAMP,
                    updated_at=STAMP,
                ),
                store=store,
            )
            rebuild_scenes("tools-store-scene", now=STAMP, store=store)

            record = read_scene("tools-store-scene", "art", store=store)

        self.assertIsNotNone(record)
        self.assertEqual(record.summary, "gradient brushes for poster layouts")


class SharedBudgetTest(unittest.TestCase):
    def test_atom_and_scene_calls_spend_one_shared_turn_budget(self):
        session = "tools-budget"
        store_atom(session, "a-1", "gradient brushes for poster layouts")
        rebuild_scenes(session, now=STAMP)
        budget = TurnSearchBudget()

        for _ in range(2):
            self.assertTrue(search_atoms(session, "gradient brushes", budget=budget))
        self.assertTrue(search_scenes(session, "gradient", budget=budget))

        self.assertEqual(search_atoms(session, "gradient brushes", budget=budget), [])
        self.assertEqual(search_scenes(session, "gradient", budget=budget), [])
        self.assertEqual(budget.used, 3)


if __name__ == "__main__":
    unittest.main()
