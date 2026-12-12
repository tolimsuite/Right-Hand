"""Behavior checks for memory maintenance running across every stored scope."""

import tempfile
import unittest
from datetime import UTC, datetime, timedelta
from pathlib import Path

from entry.scoped_memory_maintenance import ScopedMemoryMaintenance
from write.persistence import MemoryStore, open_store

STAMP = datetime(2026, 5, 1, 9, 0, tzinfo=UTC)


class ScopedMaintenanceTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def test_each_scope_is_consolidated_on_its_own(self):
        self.store.append("sess-a", "I prefer warm gradients for posters", at=STAMP, team_id="alpha")
        self.store.append("sess-b", "I prefer muted palettes for editors", at=STAMP, team_id="beta")
        maintenance = ScopedMemoryMaintenance(store=self.store)

        reports = maintenance.run_due(now=STAMP + timedelta(minutes=2))

        self.assertEqual([report.consolidated for report in reports], [("sess-a",), ("sess-b",)])
        self.assertTrue(self.store.listed("sess-a", team_id="alpha"))
        self.assertTrue(self.store.listed("sess-b", team_id="beta"))
        self.assertEqual(self.store.atom_count("sess-a", team_id="beta"), 0)
        self.assertEqual(self.store.atom_count("sess-b", team_id="alpha"), 0)

    def test_scopes_without_stored_data_are_skipped(self):
        self.store.append("sess-c", "I prefer warm gradients for posters", at=STAMP, team_id="alpha")
        maintenance = ScopedMemoryMaintenance(store=self.store)

        reports = maintenance.run_due(now=STAMP)

        self.assertEqual(len(reports), 1)
        self.assertEqual(reports[0].consolidated, ())

    def test_an_empty_store_runs_no_maintenance(self):
        reports = ScopedMemoryMaintenance(store=self.store).run_due(now=STAMP)

        self.assertEqual(reports, ())
