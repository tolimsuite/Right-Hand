"""Behavior checks for L2 scene grouping, summaries, and refresh gating."""

import unittest
from datetime import UTC, datetime, timedelta

from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.scenes import (
    SCENE_REFRESH_DELAY_SECONDS,
    SCENE_REFRESH_MIN_INTERVAL_SECONDS,
    SCENE_SUMMARY_CHARS,
    rebuild_scenes,
    rebuilt_at,
    refresh_scenes,
    scenes,
    scenes_due,
)

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def store_atom(session, atom_id, content, *, scene="studio", priority=70, version=1, at=STAMP):
    atom_store.put(
        MemoryAtom(
            atom_id=atom_id,
            session_id=session,
            kind="episodic",
            content=content,
            priority=priority,
            scene_name=scene,
            source_message_ids=(f"src-{atom_id}",),
            timestamps=(at.isoformat(),),
            version=version,
            created_at=at,
            updated_at=at,
        )
    )


class SceneRebuildTest(unittest.TestCase):
    def test_rebuild_groups_atoms_by_scene_name(self):
        session = "scene-group"
        store_atom(session, "a-studio-1", "gradient brushes for posters", priority=72)
        store_atom(session, "a-studio-2", "muted palettes for editors", priority=66)
        store_atom(session, "a-launch", "launch poster shipped yesterday", scene="launch", priority=80)

        records = rebuild_scenes(session, now=STAMP)

        self.assertEqual({record.path for record in records}, {"scenes/studio.md", "scenes/launch.md"})
        by_name = {record.scene_name: record for record in records}
        self.assertEqual(by_name["studio"].atom_versions, (("a-studio-1", 1), ("a-studio-2", 1)))
        self.assertEqual(by_name["studio"].priority, 72)
        self.assertEqual(by_name["launch"].priority, 80)
        self.assertIn("gradient brushes", by_name["studio"].summary)
        self.assertEqual(by_name["studio"].updated_at, STAMP)
        self.assertEqual([record.path for record in scenes(session)], ["scenes/launch.md", "scenes/studio.md"])

    def test_scene_summary_keeps_top_priority_atoms(self):
        session = "scene-summary-rank"
        store_atom(session, "a-low-1", "low priority background note", priority=55)
        store_atom(session, "a-low-2", "another low priority note", priority=54)
        store_atom(session, "a-high", "highest priority guideline for poster exports", priority=95)
        store_atom(session, "a-mid", "medium priority palette choice", priority=70)

        record = rebuild_scenes(session, now=STAMP)[0]

        self.assertTrue(record.summary.startswith("highest priority guideline"))
        self.assertIn("medium priority", record.summary)
        self.assertNotIn("another low priority", record.summary)
        self.assertLess(record.summary.index("highest priority"), record.summary.index("medium priority"))

    def test_scene_summary_truncates_long_content(self):
        session = "scene-summary-truncate"
        store_atom(session, "a-long", "highest priority guideline for poster exports " * 12, priority=95)

        record = rebuild_scenes(session, now=STAMP)[0]

        self.assertLessEqual(len(record.summary), SCENE_SUMMARY_CHARS)
        self.assertTrue(record.summary.endswith("…"))

    def test_rebuild_removes_scenes_whose_atoms_disappeared(self):
        session = "scene-orphan"
        store_atom(session, "a-studio", "gradient brushes for posters")
        store_atom(session, "a-launch", "launch poster shipped yesterday", scene="launch")
        rebuild_scenes(session, now=STAMP)

        atom_store.remove(session, ["a-launch"])
        records = rebuild_scenes(session, now=STAMP + timedelta(minutes=1))

        self.assertEqual([record.path for record in records], ["scenes/studio.md"])

    def test_unchanged_rebuild_keeps_the_content_stamp(self):
        session = "scene-stable"
        store_atom(session, "a-1", "gradient brushes for posters", at=STAMP)
        built = rebuild_scenes(session, now=STAMP)

        rebuilt = rebuild_scenes(session, now=STAMP + timedelta(minutes=1))
        rebuilt_stamp = rebuilt_at(session)
        store_atom(session, "a-1", "gradient brushes for posters", at=STAMP, version=2)
        changed = rebuild_scenes(session, now=STAMP + timedelta(minutes=2))

        self.assertEqual(rebuilt[0].updated_at, built[0].updated_at)
        self.assertEqual(rebuilt_stamp, STAMP + timedelta(minutes=1))
        self.assertEqual(changed[0].updated_at, STAMP + timedelta(minutes=2))


class SceneRefreshGateTest(unittest.TestCase):
    def test_cold_start_waits_for_the_delay_after_l1(self):
        session = "scene-gate-cold"
        store_atom(session, "a-1", "gradient brushes for posters", at=STAMP)

        self.assertFalse(scenes_due(session, now=STAMP + timedelta(seconds=SCENE_REFRESH_DELAY_SECONDS - 1)))
        self.assertTrue(scenes_due(session, now=STAMP + timedelta(seconds=SCENE_REFRESH_DELAY_SECONDS)))

    def test_rebuild_holds_off_the_next_refresh_for_the_min_interval(self):
        session = "scene-gate-interval"
        store_atom(session, "a-1", "gradient brushes for posters", at=STAMP)
        rebuilt_at = STAMP + timedelta(seconds=SCENE_REFRESH_DELAY_SECONDS)
        rebuild_scenes(session, now=rebuilt_at)

        self.assertFalse(scenes_due(session, now=rebuilt_at + timedelta(seconds=60)))
        self.assertTrue(
            scenes_due(session, now=rebuilt_at + timedelta(seconds=SCENE_REFRESH_MIN_INTERVAL_SECONDS))
        )

    def test_refresh_scenes_only_rebuilds_when_due(self):
        session = "scene-gate-refresh"
        store_atom(session, "a-1", "gradient brushes for posters", at=STAMP)
        built = rebuild_scenes(session, now=STAMP)
        store_atom(session, "a-2", "muted palettes for editors", priority=66, at=STAMP + timedelta(minutes=5))

        early = refresh_scenes(session, now=STAMP + timedelta(minutes=6))
        late = refresh_scenes(session, now=STAMP + timedelta(seconds=SCENE_REFRESH_MIN_INTERVAL_SECONDS))

        self.assertEqual(early[0].atom_versions, built[0].atom_versions)
        self.assertEqual(len(late[0].atom_versions), 2)

    def test_empty_session_and_naive_timestamps_are_rejected(self):
        self.assertFalse(scenes_due("scene-gate-empty"))
        self.assertEqual(rebuild_scenes("scene-gate-empty"), scenes("scene-gate-empty"))
        with self.assertRaises(ValueError):
            scenes_due("scene-gate-empty", now=datetime(2026, 3, 1, 9, 0))


if __name__ == "__main__":
    unittest.main()
