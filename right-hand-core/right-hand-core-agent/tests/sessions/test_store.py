"""Behavior checks for explicit-id sessions used by runs."""

import unittest

from sessions.store import SessionStore


class SessionEnsureTest(unittest.TestCase):
    def test_ensure_creates_a_session_under_the_caller_id(self):
        sessions = SessionStore()

        session = sessions.ensure("task-1", title="run task-1")

        self.assertEqual(session.id, "task-1")
        self.assertEqual(session.title, "run task-1")
        self.assertEqual(sessions.messages("task-1"), ())

    def test_ensure_returns_the_existing_session_without_resetting_history(self):
        sessions = SessionStore()
        sessions.ensure("task-2", title="run task-2")
        sessions.append_message("task-2", "user", "make a poster")

        session = sessions.ensure("task-2", title="other title")

        self.assertEqual(session.title, "run task-2")
        self.assertEqual(
            [(message.role, message.content) for message in sessions.messages("task-2")],
            [("user", "make a poster")],
        )

    def test_ensure_rejects_a_blank_session_id(self):
        with self.assertRaises(ValueError):
            SessionStore().ensure(" ", title="run")
