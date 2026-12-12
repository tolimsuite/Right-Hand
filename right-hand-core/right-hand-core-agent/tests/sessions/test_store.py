"""Behavior checks for explicit-id sessions used by runs."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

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


class SessionStateTest(unittest.TestCase):
    def test_disable_then_enable_toggles_the_stopped_marker(self):
        sessions = SessionStore()
        sessions.ensure("task-3")

        disabled = sessions.disable("task-3")

        self.assertTrue(sessions.is_stopped("task-3"))
        self.assertEqual(disabled.id, "task-3")
        enabled = sessions.enable("task-3")
        self.assertFalse(sessions.is_stopped("task-3"))
        self.assertGreaterEqual(enabled.updated_at, disabled.updated_at)

    def test_enable_and_disable_reject_unknown_sessions(self):
        sessions = SessionStore()

        with self.assertRaises(LookupError):
            sessions.enable("missing")
        with self.assertRaises(LookupError):
            sessions.disable("missing")


class SessionPersistenceTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)

    def test_sessions_messages_and_disabled_state_survive_a_restart(self):
        clock = lambda: datetime(2026, 5, 1, 9, 0, tzinfo=UTC)
        sessions = SessionStore(self.directory, clock=clock)
        created = sessions.create("poster work")
        sessions.append_message(created.id, "user", "draft a poster")
        sessions.append_message(created.id, "assistant", "warm gradient beats")
        sessions.disable(created.id)

        reopened = SessionStore(self.directory)

        restored = reopened.get(created.id)
        self.assertEqual(restored.title, "poster work")
        self.assertEqual(restored.created_at, created.created_at)
        self.assertEqual(
            [(message.seq, message.role, message.content) for message in reopened.messages(created.id)],
            [(1, "user", "draft a poster"), (2, "assistant", "warm gradient beats")],
        )
        self.assertTrue(reopened.is_stopped(created.id))

    def test_branch_links_and_history_survive_a_restart(self):
        sessions = SessionStore(self.directory)
        created = sessions.create("storyboard")
        sessions.append_message(created.id, "user", "beat one")
        sessions.append_message(created.id, "assistant", "beat two")
        branch = sessions.branch(created.id, from_seq=1)

        reopened = SessionStore(self.directory)

        restored = reopened.get(branch.id)
        self.assertEqual(restored.parent_id, created.id)
        self.assertEqual(restored.branch_from_message, 1)
        self.assertEqual(
            [message.content for message in reopened.messages(branch.id)], ["beat one"]
        )

    def test_an_in_memory_store_writes_nothing(self):
        sessions = SessionStore()
        sessions.create("ephemeral")

        self.assertEqual(list(self.directory.iterdir()), [])

    def test_a_corrupt_store_file_fails_loudly(self):
        (self.directory / "sessions.json").write_text("{not json", encoding="utf-8")

        with self.assertRaises(ValueError):
            SessionStore(self.directory)
