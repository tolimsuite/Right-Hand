"""Behavior checks for retention cutoffs and minimum-retain floors."""

import unittest
from datetime import UTC, datetime, timedelta

from write import atoms as atom_store
from write import store as message_log
from write.atoms import MemoryAtom
from write.retention import clean
from write.store import append

NOW = datetime(2026, 3, 10, 9, 0, tzinfo=UTC)


def store_atom(session, atom_id, *, updated_at):
    atom_store.put(
        MemoryAtom(
            atom_id=atom_id,
            session_id=session,
            kind="episodic",
            content=f"gradient brushes note {atom_id}",
            priority=70,
            scene_name="studio",
            source_message_ids=(f"src-{atom_id}",),
            timestamps=(updated_at.isoformat(),),
            version=1,
            created_at=updated_at,
            updated_at=updated_at,
        )
    )


class RetentionTest(unittest.TestCase):
    def test_l0_floor_blocks_pruning_when_total_is_small(self):
        session = "retain-l0-floor"
        append(session, "gradient brushes note one", at=NOW - timedelta(days=5))
        append(session, "gradient brushes note two", at=NOW - timedelta(days=5))
        append(session, "gradient brushes note three", at=NOW - timedelta(hours=1))

        report = clean(2, session_id=session, now=NOW)

        self.assertTrue(report.skipped_l0)
        self.assertEqual(report.removed_l0, 0)
        self.assertEqual(message_log.count(session), 3)

    def test_l0_pruning_respects_cutoff_once_above_the_floor(self):
        session = "retain-l0-prune"
        append(session, "gradient brushes note one", at=NOW - timedelta(days=5))
        append(session, "gradient brushes note two", at=NOW - timedelta(days=5))
        append(session, "gradient brushes note three", at=NOW - timedelta(hours=1))

        report = clean(2, session_id=session, now=NOW, min_retain_l0=1)

        self.assertFalse(report.skipped_l0)
        self.assertEqual(report.removed_l0, 2)
        self.assertEqual(message_log.count(session), 1)

    def test_l1_floor_blocks_pruning_and_prunes_beyond_it(self):
        session = "retain-l1-floor"
        for atom_id in ("a-1", "a-2", "a-3"):
            store_atom(session, atom_id, updated_at=NOW - timedelta(days=5))

        blocked = clean(2, session_id=session, now=NOW)

        self.assertTrue(blocked.skipped_l1)
        self.assertEqual(blocked.removed_l1, 0)
        self.assertEqual(atom_store.count(session), 3)

        pruned = clean(2, session_id=session, now=NOW, min_retain_l1=1)

        self.assertFalse(pruned.skipped_l1)
        self.assertEqual(pruned.removed_l1, 3)
        self.assertEqual(atom_store.count(session), 0)

    def test_recent_atom_survives_the_natural_day_cutoff(self):
        session = "retain-l1-recent"
        store_atom(session, "a-recent", updated_at=NOW - timedelta(days=1))

        report = clean(2, session_id=session, now=NOW, min_retain_l1=0)

        self.assertEqual(report.removed_l1, 0)
        self.assertEqual(atom_store.count(session), 1)

    def test_invalid_retention_days_is_rejected(self):
        with self.assertRaises(ValueError):
            clean(0)
        with self.assertRaises(ValueError):
            clean(-3)


if __name__ == "__main__":
    unittest.main()
