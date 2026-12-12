"""Behavior checks for caller-driven memory maintenance ticks."""

import tempfile
import unittest
from datetime import UTC, datetime, timedelta
from pathlib import Path

from write import atoms as atom_store
from write import store as message_log
from write.atoms import MemoryAtom
from write.extraction import ExtractedMemory, ExtractionError
from write.persistence import MemoryStore, open_store
from write.scheduler import RETENTION_STATE_KEY, RETENTION_STATE_SESSION, MemoryMaintenance

NOW = datetime(2026, 3, 10, 9, 0, tzinfo=UTC)


class FakeExtractor:
    def __init__(self, memories=None, error=None):
        self.memories = [] if memories is None else memories
        self.error = error

    def extract(self, entries):
        if self.error is not None:
            raise self.error
        return self.memories


def atom(session, atom_id, *, content="gradient brushes for posters", kind="episodic", priority=70, at=NOW):
    return MemoryAtom(
        atom_id=atom_id,
        session_id=session,
        kind=kind,
        content=content,
        priority=priority,
        scene_name="studio",
        source_message_ids=(f"src-{atom_id}",),
        timestamps=(at.isoformat(),),
        version=1,
        created_at=at,
        updated_at=at,
    )


class StoreMaintenanceTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def maintenance(self, **overrides) -> MemoryMaintenance:
        options = {"clock": lambda: NOW, "store": self.store, "min_retain_l0": 0, "min_retain_l1": 0}
        options.update(overrides)
        return MemoryMaintenance(**options)

    def mark_retention_done_today(self) -> None:
        self.store.write_state(RETENTION_STATE_SESSION, RETENTION_STATE_KEY, NOW.isoformat())

    def test_turn_threshold_triggers_one_consolidation_per_batch(self):
        for index in range(5):
            self.store.append("turns", f"I prefer muted palettes number {index}", at=NOW)
        maintenance = self.maintenance()

        first = maintenance.run_due(NOW)
        second = maintenance.run_due(NOW)

        self.assertEqual(first.consolidated, ("turns",))
        self.assertEqual(second.consolidated, ())
        self.assertTrue(self.store.listed("turns"))
        self.assertEqual(self.store.pending("turns"), [])

    def test_idle_time_triggers_consolidation_below_the_turn_threshold(self):
        self.store.append("idle", "I prefer muted palettes", at=NOW - timedelta(minutes=2))
        self.store.append("idle", "I like gradient brushes", at=NOW - timedelta(minutes=2))

        report = self.maintenance().run_due(NOW)

        self.assertEqual(report.consolidated, ("idle",))
        self.assertTrue(self.store.listed("idle"))

    def test_scene_refresh_waits_for_the_delay_after_l1(self):
        store = self.store
        self.mark_retention_done_today()
        store.put(atom("scenes", "a-1"))
        maintenance = self.maintenance()

        early = maintenance.run_due(NOW)
        late = maintenance.run_due(NOW + timedelta(seconds=10))

        self.assertEqual(early.refreshed_scenes, ())
        self.assertEqual(late.refreshed_scenes, ("scenes",))
        self.assertEqual([record.scene_name for record in store.scenes("scenes")], ["studio"])

    def test_scene_max_interval_forces_refresh_without_keyword_gate(self):
        self.mark_retention_done_today()
        self.store.put(atom("forced", "a-1"))
        maintenance = self.maintenance(scene_delay_seconds=100_000, scene_min_interval_seconds=0)

        self.assertEqual(maintenance.run_due(NOW).refreshed_scenes, ())
        report = maintenance.run_due(NOW + timedelta(seconds=3600))

        self.assertEqual(report.refreshed_scenes, ("forced",))

    def test_unchanged_scene_refreshes_keep_the_content_stamp(self):
        self.mark_retention_done_today()
        self.store.put(atom("steady", "a-1"))
        maintenance = self.maintenance(scene_delay_seconds=0, scene_min_interval_seconds=0)

        first = maintenance.run_due(NOW)
        content_stamp = self.store.scenes("steady")[0].updated_at
        second = maintenance.run_due(NOW + timedelta(minutes=1))

        self.assertEqual(first.refreshed_scenes, ("steady",))
        self.assertEqual(second.refreshed_scenes, ("steady",))
        self.assertEqual(self.store.scenes("steady")[0].updated_at, content_stamp)

    def test_injected_extractor_drives_the_consolidation_tick(self):
        self.mark_retention_done_today()
        for index in range(5):
            self.store.append("llm", f"I prefer muted palettes variant {index}", at=NOW - timedelta(minutes=5))
        extractor = FakeExtractor(
            [
                ExtractedMemory(
                    content="The user prefers muted palettes",
                    kind="persona",
                    priority=85,
                    source_message_ids=("m00001",),
                    scene_name="palette",
                )
            ]
        )

        report = self.maintenance(extractor=extractor).run_due(NOW)

        self.assertEqual(report.consolidated, ("llm",))
        self.assertEqual([record.content for record in self.store.listed("llm")], ["The user prefers muted palettes"])

    def test_extractor_failure_degrades_to_deterministic_consolidation(self):
        self.mark_retention_done_today()
        for index in range(5):
            self.store.append("fallback", f"I prefer muted palettes variant {index}", at=NOW - timedelta(minutes=5))

        report = self.maintenance(extractor=FakeExtractor(error=ExtractionError("bad payload"))).run_due(NOW)

        self.assertEqual(report.consolidated, ("fallback",))
        self.assertTrue(self.store.listed("fallback"))
        self.assertEqual(self.store.pending("fallback"), [])

    def test_persona_rebuilds_when_it_is_due(self):
        self.store.put(atom("persona", "a-pref", content="I prefer muted palettes", kind="persona"))
        maintenance = self.maintenance()

        first = maintenance.run_due(NOW)
        second = maintenance.run_due(NOW + timedelta(minutes=1))

        self.assertEqual(first.rebuilt_personas, ("persona",))
        self.assertEqual(second.rebuilt_personas, ())
        self.assertIsNotNone(self.store.persona("persona"))

    def test_retention_runs_once_per_local_day_and_persists_the_state(self):
        self.store.append("retain", "old gradient note", at=NOW - timedelta(days=40))
        maintenance = self.maintenance(retention_days=30)

        first = maintenance.run_due(NOW)
        same_day = maintenance.run_due(NOW + timedelta(hours=1))
        next_instance = self.maintenance().run_due(NOW + timedelta(hours=2))
        next_day = maintenance.run_due(NOW + timedelta(days=1))

        self.assertIsNotNone(first.retention)
        self.assertEqual(first.retention.removed_l0, 1)
        self.assertIsNone(same_day.retention)
        self.assertIsNone(next_instance.retention)
        self.assertIsNotNone(next_day.retention)

    def test_invalid_configuration_is_rejected(self):
        with self.assertRaises(ValueError):
            self.maintenance(retention_days=0)
        with self.assertRaises(ValueError):
            self.maintenance(scene_min_interval_seconds=3600, scene_max_interval_seconds=60)
        with self.assertRaises(ValueError):
            self.maintenance().start(interval_seconds=0)

    def test_start_rejects_a_second_daemon_and_stop_is_idempotent(self):
        maintenance = self.maintenance()

        maintenance.start(interval_seconds=3600)
        try:
            with self.assertRaises(RuntimeError):
                maintenance.start(interval_seconds=3600)
        finally:
            maintenance.stop()

        maintenance.stop()

    def test_naive_now_is_rejected(self):
        with self.assertRaises(ValueError):
            self.maintenance().run_due(datetime(2026, 3, 10, 9, 0))


class InMemoryMaintenanceTest(unittest.TestCase):
    def test_default_maintenance_runs_on_the_in_memory_pipeline(self):
        session = "scheduler-memory"
        message_log.append(session, "I prefer muted palettes", at=NOW - timedelta(minutes=2))

        report = MemoryMaintenance(clock=lambda: NOW).run_due(NOW)

        self.assertIn(session, report.consolidated)
        self.assertTrue(atom_store.listed(session))


if __name__ == "__main__":
    unittest.main()
