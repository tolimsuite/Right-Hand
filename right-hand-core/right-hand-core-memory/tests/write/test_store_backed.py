"""Behavior checks for the store-backed write pipeline: log, atoms, scenes, persona, retention, consolidation."""

import tempfile
import unittest
from datetime import UTC, datetime, timedelta
from pathlib import Path

from write import atoms as atom_store
from write import consolidate
from write import persona as persona_store
from write import retention
from write import scenes as scene_store
from write import store as message_log
from write.atoms import MemoryAtom
from write.persistence import MemoryStore, open_store

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def atom(session, atom_id, *, content="gradient brushes for posters", kind="episodic", priority=70, scene="studio", at=STAMP):
    return MemoryAtom(
        atom_id=atom_id,
        session_id=session,
        kind=kind,
        content=content,
        priority=priority,
        scene_name=scene,
        source_message_ids=(f"src-{atom_id}",),
        timestamps=(at.isoformat(),),
        version=1,
        created_at=at,
        updated_at=at,
    )


class StoreBackedTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)


class MessageLogDelegationTest(StoreBackedTestCase):
    def test_message_log_helpers_delegate_to_the_store(self):
        first = message_log.append("log", "gradient brushes for posters", at=STAMP, role="assistant", store=self.store)
        message_log.append("log", "muted palettes for editors", at=STAMP + timedelta(seconds=1), store=self.store)

        self.assertEqual(first.message_id, "m00001")
        self.assertEqual(first.role, "assistant")
        self.assertEqual(message_log.count("log", store=self.store), 2)
        self.assertEqual(len(message_log.messages("log", store=self.store)), 2)
        self.assertEqual(message_log.recent("log", 1, store=self.store)[0].message, "muted palettes for editors")
        self.assertIn("log", message_log.sessions(store=self.store))
        self.assertEqual(message_log.drop_older_than("log", STAMP + timedelta(milliseconds=500), store=self.store), 1)
        self.assertEqual(message_log.count("log", store=self.store), 1)

    def test_atom_helpers_delegate_and_keep_scopes_apart(self):
        atom_store.put(atom("atoms", "a-1"), store=self.store, team_id="alpha")
        atom_store.put(atom("atoms", "a-2", content="muted palettes"), store=self.store, team_id="beta")

        self.assertEqual(atom_store.count("atoms", store=self.store, team_id="alpha"), 1)
        self.assertEqual(
            [record.atom_id for record in atom_store.listed("atoms", store=self.store, team_id="alpha")],
            ["a-1"],
        )
        self.assertEqual(atom_store.get("atoms", "a-2", store=self.store, team_id="alpha"), None)
        self.assertIn("atoms", atom_store.sessions(store=self.store, team_id="beta"))


class SceneGateTest(StoreBackedTestCase):
    def test_scene_rebuild_persists_and_gates_the_next_run(self):
        atom_store.put(atom("scenes", "a-1"), store=self.store)

        self.assertFalse(scene_store.scenes_due("scenes", now=STAMP, delay_seconds=10, store=self.store))
        self.assertTrue(
            scene_store.scenes_due("scenes", now=STAMP + timedelta(seconds=10), delay_seconds=10, store=self.store)
        )
        rebuilt = scene_store.rebuild_scenes("scenes", now=STAMP, store=self.store)

        self.assertEqual([record.path for record in rebuilt], ["scenes/studio.md"])
        self.assertEqual(scene_store.rebuilt_at("scenes", store=self.store), STAMP)
        self.assertFalse(
            scene_store.scenes_due(
                "scenes",
                now=STAMP + timedelta(seconds=899),
                delay_seconds=10,
                min_interval_seconds=900,
                store=self.store,
            )
        )
        self.assertTrue(
            scene_store.scenes_due(
                "scenes",
                now=STAMP + timedelta(seconds=900),
                delay_seconds=10,
                min_interval_seconds=900,
                store=self.store,
            )
        )

    def test_prune_drops_scenes_whose_atoms_disappeared(self):
        atom_store.put(atom("prune", "a-1"), store=self.store)
        atom_store.put(atom("prune", "a-2", content="launch poster", scene="launch"), store=self.store)
        scene_store.rebuild_scenes("prune", now=STAMP, store=self.store)
        atom_store.remove("prune", ["a-2"], store=self.store)

        removed = scene_store.prune("prune", now=STAMP + timedelta(minutes=1), store=self.store)

        self.assertEqual(removed, 1)
        self.assertEqual([record.scene_name for record in scene_store.scenes("prune", store=self.store)], ["studio"])


class PersonaPersistenceTest(StoreBackedTestCase):
    def test_persona_rebuild_versions_only_on_change_and_survives_reopen(self):
        atom_store.put(atom("persona", "a-pref", content="I prefer muted palettes", kind="persona"), store=self.store)

        first = persona_store.rebuild_persona("persona", now=STAMP, store=self.store)
        second = persona_store.rebuild_persona("persona", now=STAMP + timedelta(minutes=5), store=self.store)
        atom_store.put(
            atom("persona", "a-rule", content="Always export previews as PNG", kind="instruction", priority=92),
            store=self.store,
        )
        third = persona_store.rebuild_persona("persona", now=STAMP + timedelta(minutes=6), store=self.store)

        self.assertEqual(second.version, first.version)
        self.assertEqual(third.version, 2)
        self.assertIn("Always export previews", third.content)
        self.assertEqual(persona_store.persona("persona", store=self.store), third)

    def test_persona_is_dropped_when_no_sources_remain(self):
        atom_store.put(atom("persona-drop", "a-event", content="launch shipped yesterday"), store=self.store)

        self.assertIsNone(persona_store.rebuild_persona("persona-drop", now=STAMP, store=self.store))
        self.assertIsNone(persona_store.persona("persona-drop", store=self.store))

    def test_persona_due_and_reconcile_work_on_the_store(self):
        atom_store.put(atom("persona-due", "a-pref", content="I prefer muted palettes", kind="persona"), store=self.store)

        self.assertTrue(persona_store.persona_due("persona-due", now=STAMP, store=self.store))
        persona_store.rebuild_persona("persona-due", now=STAMP, store=self.store)
        self.assertFalse(
            persona_store.persona_due("persona-due", now=STAMP + timedelta(minutes=1), every_n=2, store=self.store)
        )
        atom_store.put(
            atom("persona-due", "a-new", content="I live in Shanghai", kind="persona", priority=82),
            store=self.store,
        )
        self.assertTrue(persona_store.reconcile("persona-due", now=STAMP + timedelta(minutes=2), store=self.store))
        self.assertIn("Shanghai", persona_store.persona("persona-due", store=self.store).content)


class RetentionWithStoreTest(StoreBackedTestCase):
    def test_cleanup_prunes_store_rows_and_derived_documents(self):
        message_log.append("retain", "old gradient note", at=STAMP - timedelta(days=5), store=self.store)
        message_log.append("retain", "fresh gradient note", at=STAMP, store=self.store)
        atom_store.put(atom("retain", "a-archive", at=STAMP - timedelta(days=5)), store=self.store)
        atom_store.put(atom("retain", "a-fresh", content="fresh launch note", at=STAMP), store=self.store)
        atom_store.put(
            atom("retain", "a-old-pref", content="I prefer muted palettes", kind="persona", at=STAMP - timedelta(days=5)),
            store=self.store,
        )
        scene_store.rebuild_scenes("retain", now=STAMP, store=self.store)
        persona_store.rebuild_persona("retain", now=STAMP, store=self.store)

        report = retention.clean(
            2,
            now=STAMP,
            min_retain_l0=0,
            min_retain_l1=0,
            store=self.store,
        )

        self.assertEqual(report.removed_l0, 1)
        self.assertEqual(report.removed_l1, 2)
        self.assertTrue(report.persona_rebuilt)
        self.assertEqual(message_log.count("retain", store=self.store), 1)
        self.assertEqual([record.atom_id for record in atom_store.listed("retain", store=self.store)], ["a-fresh"])
        self.assertIsNone(persona_store.persona("retain", store=self.store))

    def test_repeated_cleanups_keep_unchanged_scene_content(self):
        atom_store.put(atom("retain-stable", "a-1"), store=self.store)
        atom_store.put(atom("retain-stable", "a-2", content="muted palettes", at=STAMP), store=self.store)
        scene_store.rebuild_scenes("retain-stable", now=STAMP, store=self.store)
        content_stamp = scene_store.scenes("retain-stable", store=self.store)[0].updated_at

        for day in (1, 2):
            retention.clean(
                30,
                now=STAMP + timedelta(days=day),
                min_retain_l0=0,
                min_retain_l1=0,
                store=self.store,
            )

        self.assertEqual(scene_store.scenes("retain-stable", store=self.store)[0].updated_at, content_stamp)


class ConsolidationWithStoreTest(StoreBackedTestCase):
    def test_consolidation_consumes_store_messages_once(self):
        for index in range(5):
            message_log.append(
                "consolidate",
                f"I prefer muted palettes number {index}",
                at=STAMP + timedelta(seconds=index),
                store=self.store,
            )

        self.assertTrue(consolidate.should_consolidate("consolidate", now=STAMP + timedelta(minutes=1), store=self.store))
        result = consolidate.consolidate("consolidate", now=STAMP + timedelta(minutes=1), store=self.store)

        self.assertTrue(result.written)
        self.assertTrue(atom_store.listed("consolidate", store=self.store))
        self.assertEqual(self.store.pending("consolidate"), [])
        self.assertFalse(consolidate.should_consolidate("consolidate", now=STAMP + timedelta(minutes=2), store=self.store))

        second = consolidate.consolidate("consolidate", now=STAMP + timedelta(minutes=3), store=self.store)

        self.assertEqual(second.written, ())


if __name__ == "__main__":
    unittest.main()
