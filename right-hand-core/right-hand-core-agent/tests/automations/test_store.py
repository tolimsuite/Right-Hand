"""Behavior checks for the persistent automation registry and scheduler rebuild."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from automations.cron import CronExpression
from automations.runner import AutomationRunner
from automations.store import Automation, AutomationStore

STAMP = datetime(2026, 5, 1, 9, 0, tzinfo=UTC)


def automation(name="daily-digest", *, enabled=True):
    return Automation(
        name=name,
        cron=CronExpression.parse("0 9 * * *"),
        prompt="Summarize yesterday.",
        enabled=enabled,
    )


class AutomationStorePersistenceTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)

    def test_automations_survive_a_restart_with_their_enabled_flag(self):
        store = AutomationStore(self.directory)
        store.add(automation())
        store.add(automation("weekly-review", enabled=False))

        reopened = AutomationStore(self.directory)

        listed = reopened.list()
        self.assertEqual([item.name for item in listed], ["daily-digest", "weekly-review"])
        self.assertTrue(reopened.get("daily-digest").enabled)
        self.assertFalse(reopened.get("weekly-review").enabled)
        self.assertEqual(reopened.get("daily-digest").cron.source, "0 9 * * *")
        self.assertEqual(reopened.get("daily-digest").prompt, "Summarize yesterday.")

    def test_delete_and_enable_toggles_survive_a_restart(self):
        store = AutomationStore(self.directory)
        store.add(automation())
        store.add(automation("temporary"))
        store.disable("daily-digest")
        store.remove("temporary")

        reopened = AutomationStore(self.directory)

        self.assertEqual([item.name for item in reopened.list()], ["daily-digest"])
        self.assertFalse(reopened.get("daily-digest").enabled)

    def test_the_rebuilt_store_still_schedules_due_automations(self):
        store = AutomationStore(self.directory)
        store.add(automation())

        reopened = AutomationStore(self.directory)
        runner = AutomationRunner(reopened)

        due = runner.due(STAMP)

        self.assertEqual([item.name for item in due], ["daily-digest"])
        runner.mark_run("daily-digest", STAMP)
        self.assertEqual(runner.due(STAMP), ())

    def test_an_in_memory_store_writes_nothing(self):
        AutomationStore().add(automation())

        self.assertEqual(list(self.directory.iterdir()), [])

    def test_a_corrupt_store_file_fails_loudly(self):
        (self.directory / "automations.json").write_text("[1, 2", encoding="utf-8")

        with self.assertRaises(ValueError):
            AutomationStore(self.directory)
