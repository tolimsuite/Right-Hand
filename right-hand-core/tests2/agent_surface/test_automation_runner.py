"""Behavior checks for the automation store and the minute-granularity runner."""

import unittest
from datetime import UTC, datetime

from automations.cron import CronExpression
from automations.runner import AutomationRunner
from automations.store import Automation, AutomationStore

START = datetime(2026, 1, 5, 9, 5, tzinfo=UTC)


def automation(name: str, expression: str = "*/5 * * * *", *, enabled: bool = True) -> Automation:
    return Automation(name=name, cron=CronExpression.parse(expression), prompt=f"Run {name}.", enabled=enabled)


def build_runner(*automations: Automation) -> tuple[AutomationStore, AutomationRunner]:
    store = AutomationStore()
    for item in automations:
        store.add(item)
    return store, AutomationRunner(store, clock=lambda: START)


class AutomationStoreTest(unittest.TestCase):
    def test_duplicate_names_are_rejected_and_listing_is_sorted(self):
        store = AutomationStore()
        store.add(automation("beta"))
        store.add(automation("alpha"))

        self.assertEqual([item.name for item in store.list()], ["alpha", "beta"])
        with self.assertRaises(ValueError) as raised:
            store.add(automation("alpha"))

        self.assertEqual(str(raised.exception), "automation_exists: alpha")

    def test_enable_and_disable_flip_the_stored_flag(self):
        store = AutomationStore()
        store.add(automation("digest"))

        disabled = store.disable("digest")
        enabled = store.enable("digest")

        self.assertFalse(disabled.enabled)
        self.assertTrue(enabled.enabled)
        self.assertTrue(store.get("digest").enabled)

    def test_unknown_automations_raise_lookup_errors(self):
        store = AutomationStore()

        with self.assertRaises(LookupError) as raised:
            store.get("missing")

        self.assertEqual(str(raised.exception), "automation_not_found: missing")

    def test_invalid_definitions_are_rejected(self):
        with self.assertRaises(ValueError) as name_error:
            Automation(name="Bad Name", cron=CronExpression.parse("* * * * *"), prompt="Run it.")
        with self.assertRaises(ValueError) as prompt_error:
            Automation(name="digest", cron=CronExpression.parse("* * * * *"), prompt="  ")

        self.assertIn("automation_invalid_definition", str(name_error.exception))
        self.assertIn("automation_invalid_definition", str(prompt_error.exception))


class AutomationRunnerTest(unittest.TestCase):
    def test_due_returns_enabled_automations_for_the_current_minute(self):
        _store, runner = build_runner(automation("digest", "*/5 * * * *"), automation("hourly", "0 * * * *"))

        due = runner.due(START)

        self.assertEqual([item.name for item in due], ["digest"])
        self.assertEqual(runner.due(START.replace(minute=6)), ())

    def test_a_marked_run_is_not_due_again_within_the_same_minute(self):
        _store, runner = build_runner(automation("digest", "*/5 * * * *"))

        runner.mark_run("digest", START)
        with_seconds = START.replace(second=40)

        self.assertEqual(runner.due(with_seconds), ())
        self.assertEqual(runner.last_run("digest"), START)
        self.assertEqual([item.name for item in runner.due(START.replace(minute=10))], ["digest"])

    def test_disabled_automations_are_not_due_until_enabled(self):
        store, runner = build_runner(automation("digest", "*/5 * * * *", enabled=False))

        self.assertEqual(runner.due(START), ())
        store.enable("digest")
        self.assertEqual([item.name for item in runner.due(START)], ["digest"])

    def test_due_lists_multiple_automations_in_name_order(self):
        _store, runner = build_runner(
            automation("zeta", "* * * * *"),
            automation("alpha", "* * * * *"),
        )

        self.assertEqual([item.name for item in runner.due(START)], ["alpha", "zeta"])

    def test_unknown_automation_marking_and_naive_timestamps_are_rejected(self):
        _store, runner = build_runner(automation("digest"))

        with self.assertRaises(LookupError) as lookup_error:
            runner.mark_run("missing", START)
        with self.assertRaises(ValueError) as naive_error:
            runner.due(datetime(2026, 1, 5, 9, 5))

        self.assertEqual(str(lookup_error.exception), "automation_not_found: missing")
        self.assertIn("automation_requires_timezone_aware_timestamp", str(naive_error.exception))
