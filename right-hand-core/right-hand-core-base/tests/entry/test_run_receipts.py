"""Behavior checks for the durable run receipts behind replay and cancel."""

import json
import tempfile
import unittest
import uuid
from datetime import UTC, datetime, timedelta
from pathlib import Path

from fastapi.testclient import TestClient

from config.api import API_PREFIX
from contracts.agent_api import RunRequest, RunResponse, TaskStatus
from entry import main as entry_main
from entry.run_receipts import RunReceiptStore

STAMP = datetime(2026, 5, 1, 9, 0, tzinfo=UTC)


def succeeded(task_id: uuid.UUID) -> RunResponse:
    return RunResponse(taskId=task_id, status=TaskStatus.SUCCEEDED, operations=[])


class RunReceiptStoreTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)

    def test_recorded_responses_survive_a_reopen(self):
        task_id = uuid.uuid4()
        RunReceiptStore(self.directory).record(succeeded(task_id))

        reopened = RunReceiptStore(self.directory)

        restored = reopened.get(str(task_id))
        self.assertIsNotNone(restored)
        self.assertEqual(restored.status, TaskStatus.SUCCEEDED)
        self.assertIsNone(reopened.get(str(uuid.uuid4())))

    def test_the_oldest_receipts_are_dropped_beyond_the_capacity(self):
        store = RunReceiptStore(self.directory, max_entries=2)
        first, second, third = uuid.uuid4(), uuid.uuid4(), uuid.uuid4()
        store.record(succeeded(first))
        store.record(succeeded(second))
        store.record(succeeded(third))

        reopened = RunReceiptStore(self.directory, max_entries=2)

        self.assertIsNone(reopened.get(str(first)))
        self.assertIsNotNone(reopened.get(str(second)))
        self.assertIsNotNone(reopened.get(str(third)))

    def test_receipts_older_than_the_ttl_are_pruned(self):
        now = [STAMP]
        store = RunReceiptStore(self.directory, ttl_seconds=60.0, clock=lambda: now[0])
        task_id = uuid.uuid4()
        store.record(succeeded(task_id))

        now[0] = STAMP + timedelta(seconds=61)
        self.assertEqual(store.prune(), 1)

        self.assertIsNone(store.get(str(task_id)))
        self.assertIsNone(RunReceiptStore(self.directory).get(str(task_id)))

    def test_a_corrupt_receipt_line_fails_loudly(self):
        (self.directory / "run-receipts.jsonl").write_text('{"taskId": "x"}\n{}\n', encoding="utf-8")

        with self.assertRaises(ValueError):
            RunReceiptStore(self.directory)

    def test_a_truncated_trailing_line_is_tolerated(self):
        task_id = uuid.uuid4()
        store = RunReceiptStore(self.directory)
        store.record(succeeded(task_id))
        path = self.directory / "run-receipts.jsonl"
        path.write_text(path.read_text(encoding="utf-8") + '{"taskId": "partial"', encoding="utf-8")

        reopened = RunReceiptStore(self.directory)

        self.assertIsNotNone(reopened.get(str(task_id)))

    def test_invalid_limits_are_rejected(self):
        with self.assertRaises(ValueError):
            RunReceiptStore(self.directory, max_entries=0)
        with self.assertRaises(ValueError):
            RunReceiptStore(self.directory, ttl_seconds=0)


class RunReceiptRestartTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        self._previous = (dict(entry_main._runs), entry_main._run_receipts)
        entry_main._runs.clear()
        entry_main._run_receipts = RunReceiptStore(self.directory)
        self.addCleanup(self._restore)
        self.client = TestClient(entry_main.app)
        self.addCleanup(self.client.close)

    def _restore(self) -> None:
        previous_runs, previous_receipts = self._previous
        entry_main._runs.clear()
        entry_main._runs.update(previous_runs)
        entry_main._run_receipts = previous_receipts

    def _restart(self) -> None:
        entry_main._runs.clear()
        entry_main._run_receipts = RunReceiptStore(self.directory)

    def _request(self) -> RunRequest:
        return RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0, prompt="draft a poster")

    def test_a_finished_run_replays_after_a_restart(self):
        request = self._request()
        entry_main._run_state(request.taskId).response = succeeded(request.taskId)

        self._restart()
        response = self.client.post(API_PREFIX + "/runs", json=request.model_dump(mode="json"))

        self.assertEqual(response.status_code, 200)
        self.assertTrue(response.json()["replayed"])
        self.assertEqual(response.json()["status"], "SUCCEEDED")

    def test_cancel_still_answers_for_receipts_from_before_the_restart(self):
        cancelled = self._request()
        finished = self._request()
        entry_main._run_state(cancelled.taskId).response = RunResponse(
            taskId=cancelled.taskId, status=TaskStatus.CANCELLED, operations=[]
        )
        entry_main._run_state(finished.taskId).response = succeeded(finished.taskId)

        self._restart()

        repeated = self.client.post(f"{API_PREFIX}/runs/{cancelled.taskId}/cancel")
        refused = self.client.post(f"{API_PREFIX}/runs/{finished.taskId}/cancel")

        self.assertEqual(repeated.status_code, 204)
        self.assertEqual(refused.status_code, 409)
        self.assertEqual(refused.json()["code"], "RUN_NOT_CANCELLABLE")

    def test_unknown_tasks_stay_unknown_after_a_restart(self):
        self._restart()

        response = self.client.post(f"{API_PREFIX}/runs/{uuid.uuid4()}/cancel")

        self.assertEqual(response.status_code, 404)
        self.assertEqual(response.json()["code"], "AGENT_RUN_NOT_FOUND")

    def test_completed_states_are_recorded_on_disk(self):
        request = self._request()
        entry_main._run_state(request.taskId).response = succeeded(request.taskId)

        document = (self.directory / "run-receipts.jsonl").read_text(encoding="utf-8").splitlines()

        self.assertEqual(len(document), 1)
        self.assertEqual(json.loads(document[0])["taskId"], str(request.taskId))
