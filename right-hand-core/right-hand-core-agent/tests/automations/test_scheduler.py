"""Behavior checks for the automation scheduler."""

import threading
import unittest
from datetime import UTC, datetime

from automations.cron import CronExpression
from automations.runner import AutomationRunner
from automations.scheduler import AutomationScheduler
from automations.store import Automation, AutomationStore

NOW = datetime(2026, 1, 1, 9, 0, tzinfo=UTC)


def fixed_clock() -> datetime:
    return NOW


def automation_store(enabled: bool = True) -> AutomationStore:
    store = AutomationStore()
    store.add(
        Automation(
            name="digest",
            cron=CronExpression.parse("* * * * *"),
            prompt="Summarize yesterday.",
            enabled=enabled,
        )
    )
    return store


class AutomationSchedulerTest(unittest.TestCase):
    def test_due_automations_run_once_per_minute(self):
        store = automation_store()
        runner = AutomationRunner(store, clock=fixed_clock)
        executed: list[str] = []
        scheduler = AutomationScheduler(runner, lambda automation: executed.append(automation.name))

        first = scheduler.run_due()
        second = scheduler.run_due()

        self.assertEqual([automation.name for automation in first], ["digest"])
        self.assertEqual(second, ())
        self.assertEqual(executed, ["digest"])
        self.assertEqual(runner.last_run("digest"), NOW)

    def test_disabled_automations_are_skipped(self):
        store = automation_store(enabled=False)
        runner = AutomationRunner(store, clock=fixed_clock)
        scheduler = AutomationScheduler(runner, lambda automation: self.fail("must not run"))

        self.assertEqual(scheduler.run_due(), ())

    def test_a_failing_automation_is_logged_and_does_not_block_the_next_tick(self):
        store = automation_store()
        runner = AutomationRunner(store, clock=fixed_clock)
        calls: list[str] = []

        def execute(automation: Automation) -> None:
            calls.append(automation.name)
            raise RuntimeError("provider unavailable")

        scheduler = AutomationScheduler(runner, execute)

        with self.assertLogs("automations.scheduler", level="WARNING") as logs:
            executed = scheduler.run_due()

        self.assertEqual([automation.name for automation in executed], ["digest"])
        self.assertEqual(calls, ["digest"])
        self.assertIn("automation run failed name=digest", logs.output[0])

    def test_the_thread_executes_due_automations_until_stopped(self):
        store = automation_store()
        runner = AutomationRunner(store, clock=fixed_clock)
        executed = threading.Event()
        scheduler = AutomationScheduler(
            runner, lambda automation: executed.set(), tick_seconds=0.01
        )

        scheduler.start()
        try:
            self.assertTrue(scheduler.running)
            self.assertTrue(executed.wait(timeout=5), "automation did not run")
        finally:
            scheduler.stop()

        self.assertFalse(scheduler.running)

    def test_starting_twice_fails_loudly(self):
        scheduler = AutomationScheduler(
            AutomationRunner(automation_store(), clock=fixed_clock),
            lambda automation: None,
            tick_seconds=0.01,
        )
        scheduler.start()
        self.addCleanup(scheduler.stop)

        with self.assertRaises(RuntimeError):
            scheduler.start()

    def test_invalid_ticks_are_rejected(self):
        runner = AutomationRunner(automation_store(), clock=fixed_clock)
        with self.assertRaises(ValueError):
            AutomationScheduler(runner, lambda automation: None, tick_seconds=0)
