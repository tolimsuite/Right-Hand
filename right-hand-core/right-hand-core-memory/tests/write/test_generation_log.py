"""Behavior checks for the JSONL generation log."""

import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path

from write.generation_log import append, log_path, query

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


class GenerationLogTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.path = log_path(Path(self._temporary.name))

    def test_append_stamps_utc_time_and_query_reads_rows_back(self):
        row = append(self.path, {"session_id": "s1", "prompt_name": "recall", "prompt_version": 1}, at=STAMP)
        append(self.path, {"session_id": "s2", "prompt_name": "recall", "prompt_version": 1}, at=STAMP)

        self.assertEqual(row["at"], "2026-03-01T09:00:00+00:00")
        self.assertEqual(len(query(self.path)), 2)

    def test_query_filters_by_session_and_prompt(self):
        append(self.path, {"session_id": "s1", "prompt_name": "recall"}, at=STAMP)
        append(self.path, {"session_id": "s1", "prompt_name": "summarize"}, at=STAMP)
        append(self.path, {"session_id": "s2", "prompt_name": "recall"}, at=STAMP)

        self.assertEqual(len(query(self.path, session_id="s1")), 2)
        self.assertEqual(len(query(self.path, session_id="s1", prompt_name="recall")), 1)
        self.assertEqual(query(self.path, session_id="missing"), [])

    def test_limit_keeps_the_trailing_rows(self):
        for index in range(3):
            append(self.path, {"session_id": "s1", "index": index}, at=STAMP)

        rows = query(self.path, limit=2)

        self.assertEqual([row["index"] for row in rows], [1, 2])
        self.assertEqual(query(self.path, limit=0), [])

    def test_missing_log_file_returns_no_rows(self):
        self.assertEqual(query(self.path), [])

    def test_reserved_and_invalid_entries_are_rejected(self):
        with self.assertRaises(ValueError):
            append(self.path, {"at": "2026-01-01"}, at=STAMP)
        with self.assertRaises(ValueError):
            append(self.path, {"session_id": "s1"}, at=datetime(2026, 3, 1, 9, 0))
        with self.assertRaises(ValueError):
            query(self.path, limit=-1)


if __name__ == "__main__":
    unittest.main()
