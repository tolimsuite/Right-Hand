"""Wiring checks for the session enable/disable and steering routes."""

import tempfile
import unittest
from datetime import datetime
from pathlib import Path

from fastapi.testclient import TestClient

from config.api import API_PREFIX
from entry import main as entry_main
from sessions.store import SessionStore
from steering.queue import SessionRunQueue


class SessionRouteTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        self._previous = (entry_main._sessions, entry_main._steering)
        entry_main._sessions = SessionStore(self.directory)
        entry_main._steering = SessionRunQueue()
        self.addCleanup(self._restore)
        self.client = TestClient(entry_main.app)
        self.addCleanup(self.client.close)

    def _restore(self) -> None:
        entry_main._sessions, entry_main._steering = self._previous


class SessionEnableRouteTest(SessionRouteTestCase):
    def test_disable_then_enable_toggles_the_persisted_state(self):
        entry_main._sessions.ensure("task-9", title="run task-9")

        disabled = self.client.post(API_PREFIX + "/sessions/task-9/disable")

        self.assertEqual(disabled.status_code, 200)
        body = disabled.json()
        self.assertEqual(body["sessionId"], "task-9")
        self.assertEqual(body["title"], "run task-9")
        self.assertFalse(body["enabled"])
        self.assertIsNotNone(datetime.fromisoformat(body["updatedAt"]).tzinfo)
        self.assertTrue((self.directory / "sessions.json").exists())

        enabled = self.client.post(API_PREFIX + "/sessions/task-9/enable")

        self.assertEqual(enabled.status_code, 200)
        self.assertTrue(enabled.json()["enabled"])
        self.assertFalse(entry_main._sessions.is_stopped("task-9"))

    def test_unknown_sessions_are_not_found(self):
        for action in ("enable", "disable"):
            with self.subTest(action=action):
                response = self.client.post(f"{API_PREFIX}/sessions/missing/{action}")

                self.assertEqual(response.status_code, 404)
                self.assertEqual(response.json()["code"], "SESSION_NOT_FOUND")


class SteeringRouteTest(SessionRouteTestCase):
    def test_steering_notes_are_enqueued_for_the_session(self):
        entry_main._sessions.ensure("task-10", title="run task-10")

        response = self.client.post(
            API_PREFIX + "/sessions/task-10/steering",
            json={"text": "  switch to pastel gradients  "},
        )

        self.assertEqual(response.status_code, 202)
        body = response.json()
        self.assertEqual(body["sessionId"], "task-10")
        self.assertEqual(body["text"], "switch to pastel gradients")
        self.assertIsNotNone(datetime.fromisoformat(body["enqueuedAt"]).tzinfo)
        pending = entry_main._steering.pending("task-10")
        self.assertEqual([note.text for note in pending], ["switch to pastel gradients"])

    def test_steering_an_unknown_session_is_not_found(self):
        response = self.client.post(API_PREFIX + "/sessions/missing/steering", json={"text": "go left"})

        self.assertEqual(response.status_code, 404)
        self.assertEqual(response.json()["code"], "SESSION_NOT_FOUND")

    def test_blank_steering_text_is_rejected(self):
        entry_main._sessions.ensure("task-11")

        response = self.client.post(API_PREFIX + "/sessions/task-11/steering", json={"text": ""})

        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["code"], "INVALID_REQUEST")
        self.assertEqual(entry_main._steering.pending("task-11"), ())
