"""Wiring checks for the /automations routes and the lifespan scheduler."""

import unittest
from datetime import datetime
from unittest.mock import AsyncMock, patch

from fastapi.testclient import TestClient

from automations.runner import AutomationRunner
from automations.store import AutomationStore
from config.api import API_PREFIX
from config.settings import Settings
from entry import main as entry_main


class AutomationRouteTest(unittest.TestCase):
    def setUp(self):
        store = AutomationStore()
        self._previous = (entry_main._automation_store, entry_main._automation_runner)
        entry_main._automation_store = store
        entry_main._automation_runner = AutomationRunner(store)
        self.addCleanup(self._restore)
        self.client = TestClient(entry_main.app)
        self.addCleanup(self.client.close)

    def _restore(self) -> None:
        entry_main._automation_store, entry_main._automation_runner = self._previous

    def _create(self, **overrides):
        body = {
            "name": "daily-digest",
            "cron": "0 9 * * *",
            "prompt": "Summarize yesterday.",
        }
        body.update(overrides)
        return self.client.post(API_PREFIX + "/automations", json=body)

    def test_create_registers_the_automation_and_lists_it(self):
        response = self._create(enabled=False)

        self.assertEqual(response.status_code, 201)
        self.assertEqual(
            response.headers["Location"], API_PREFIX + "/automations/daily-digest"
        )
        self.assertEqual(
            response.json(),
            {
                "name": "daily-digest",
                "cron": "0 9 * * *",
                "prompt": "Summarize yesterday.",
                "enabled": False,
            },
        )
        listed = self.client.get(API_PREFIX + "/automations")
        self.assertEqual(listed.status_code, 200)
        self.assertEqual(listed.json()["automations"], [response.json()])

    def test_duplicate_names_are_conflicts(self):
        self.assertEqual(self._create().status_code, 201)

        response = self._create()

        self.assertEqual(response.status_code, 409)
        self.assertEqual(response.json()["code"], "AUTOMATION_EXISTS")

    def test_invalid_cron_expressions_are_rejected(self):
        response = self._create(cron="every morning")

        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["code"], "AUTOMATION_INVALID")
        self.assertEqual(self.client.get(API_PREFIX + "/automations").json()["automations"], [])

    def test_delete_removes_the_automation(self):
        self.assertEqual(self._create().status_code, 201)

        response = self.client.delete(API_PREFIX + "/automations/daily-digest")

        self.assertEqual(response.status_code, 204)
        self.assertEqual(self.client.get(API_PREFIX + "/automations").json()["automations"], [])
        self.assertEqual(
            self.client.delete(API_PREFIX + "/automations/daily-digest").status_code, 404
        )

    def test_manual_runs_execute_the_prompt_and_report_the_run_time(self):
        self.assertEqual(self._create().status_code, 201)

        with patch("entry.main._run_automation", AsyncMock()) as run_automation:
            response = self.client.post(API_PREFIX + "/automations/daily-digest/run")

        self.assertEqual(response.status_code, 200)
        automation = run_automation.call_args.args[0]
        self.assertEqual(automation.prompt, "Summarize yesterday.")
        body = response.json()
        self.assertEqual(body["name"], "daily-digest")
        ran_at = datetime.fromisoformat(body["ranAt"])
        self.assertIsNotNone(ran_at.tzinfo)
        self.assertEqual(entry_main._automation_runner.last_run("daily-digest"), ran_at)

    def test_manual_runs_of_unknown_automations_are_not_found(self):
        response = self.client.post(API_PREFIX + "/automations/missing/run")

        self.assertEqual(response.status_code, 404)
        self.assertEqual(response.json()["code"], "AUTOMATION_NOT_FOUND")

    def test_the_lifespan_starts_and_stops_the_scheduler(self):
        settings = Settings(
            memory_maintenance_enabled=False,
            automation_scheduler_enabled=True,
            automation_scheduler_tick_seconds=0.05,
        )

        with patch("entry.main._settings", settings), TestClient(entry_main.app) as client:
            scheduler = client.app.state.automation_scheduler
            self.assertIsNotNone(scheduler)
            self.assertTrue(scheduler.running)

        self.assertFalse(scheduler.running)

    def test_the_scheduler_can_be_disabled(self):
        settings = Settings(
            memory_maintenance_enabled=False, automation_scheduler_enabled=False
        )

        with patch("entry.main._settings", settings), TestClient(entry_main.app) as client:
            self.assertIsNone(client.app.state.automation_scheduler)
