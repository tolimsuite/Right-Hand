"""Behavior checks for the v1.2 cancel endpoint and the graph cancellation checks."""

import unittest
import uuid
from unittest.mock import AsyncMock, patch

from fastapi.testclient import TestClient

from config.settings import Settings
from contracts.agent_api import RunRequest
from entry import main
from graph import build
from graph.build import RunCancelled
from write import store as memory_store

CANVAS_ID = uuid.UUID("22222222-2222-2222-2222-222222222222")


def run_body(task_id: uuid.UUID) -> dict[str, object]:
    return {
        "taskId": str(task_id),
        "canvasId": str(CANVAS_ID),
        "canvasVersion": 3,
        "prompt": "Storyboard a short harbour scene",
    }


def run_request() -> RunRequest:
    return RunRequest(
        taskId=uuid.uuid4(),
        canvasId=CANVAS_ID,
        canvasVersion=3,
        prompt="Storyboard a short harbour scene",
    )


class CancelRunRouteTest(unittest.TestCase):
    def setUp(self) -> None:
        main._runs.clear()
        self.addCleanup(main._runs.clear)

    def test_cancel_unknown_run_returns_not_found(self):
        task_id = uuid.uuid4()
        with TestClient(main.app) as client:
            response = client.post(f"/v1/runs/{task_id}/cancel")

        self.assertEqual(response.status_code, 404)
        self.assertEqual(response.json(), {"code": "AGENT_RUN_NOT_FOUND", "message": "run not found"})

    def test_cancel_pending_run_returns_204_and_the_submission_reports_cancelled(self):
        task_id = uuid.uuid4()
        main._runs[str(task_id)] = main._RunState()
        observed_cancel_flags: list[bool] = []

        async def cancel_aware_run(request, settings, is_cancelled=None, usage_sink=None):
            observed_cancel_flags.append(is_cancelled())
            raise RunCancelled

        with TestClient(main.app) as client:
            cancelled = client.post(f"/v1/runs/{task_id}/cancel")
            with patch.object(main, "run_task", cancel_aware_run):
                submitted = client.post("/v1/runs", json=run_body(task_id))

        self.assertEqual(cancelled.status_code, 204)
        self.assertEqual(observed_cancel_flags, [True])
        self.assertEqual(submitted.status_code, 200)
        body = submitted.json()
        self.assertEqual(body["status"], "CANCELLED")
        self.assertEqual(body["operations"], [])
        self.assertFalse(body["replayed"])

    def test_cancel_finished_run_returns_conflict(self):
        task_id = uuid.uuid4()
        with TestClient(main.app) as client:
            with patch.object(main, "run_task", AsyncMock(return_value=[])):
                finished = client.post("/v1/runs", json=run_body(task_id))
            cancelled = client.post(f"/v1/runs/{task_id}/cancel")

        self.assertEqual(finished.json()["status"], "SUCCEEDED")
        self.assertEqual(cancelled.status_code, 409)
        self.assertEqual(cancelled.json(), {"code": "RUN_NOT_CANCELLABLE", "message": "run already finished"})

    def test_double_cancel_is_idempotent(self):
        task_id = uuid.uuid4()
        main._runs[str(task_id)] = main._RunState()
        with TestClient(main.app) as client:
            first = client.post(f"/v1/runs/{task_id}/cancel")
            second = client.post(f"/v1/runs/{task_id}/cancel")

        self.assertEqual(first.status_code, 204)
        self.assertEqual(second.status_code, 204)

    def test_repeated_submission_replays_the_cancelled_terminal(self):
        task_id = uuid.uuid4()
        run_task = AsyncMock(side_effect=RunCancelled)
        with TestClient(main.app) as client:
            with patch.object(main, "run_task", run_task):
                first = client.post("/v1/runs", json=run_body(task_id))
                second = client.post("/v1/runs", json=run_body(task_id))
            recancelled = client.post(f"/v1/runs/{task_id}/cancel")

        self.assertEqual(first.json()["status"], "CANCELLED")
        self.assertFalse(first.json()["replayed"])
        self.assertEqual(second.json()["status"], "CANCELLED")
        self.assertTrue(second.json()["replayed"])
        self.assertEqual(run_task.await_count, 1)
        self.assertEqual(recancelled.status_code, 204)


class GraphCancellationTest(unittest.IsolatedAsyncioTestCase):
    async def test_cancelled_run_stops_before_the_first_model_call(self):
        run = run_request()
        complete = AsyncMock()
        with patch.object(build, "complete", complete):
            with self.assertRaises(RunCancelled):
                await build.run_task(run, Settings(), is_cancelled=lambda: True)

        self.assertEqual(complete.await_count, 0)

    async def test_cancellation_after_generation_skips_operations_and_memory(self):
        run = run_request()
        checks = iter([False, False, False, True])
        complete = AsyncMock(side_effect=[("plan text", 5, 5), ("One beat.", 10, 20)])
        with patch.object(build, "complete", complete):
            with self.assertRaises(RunCancelled):
                await build.run_task(run, Settings(), is_cancelled=lambda: next(checks))

        self.assertEqual(complete.await_count, 2)
        self.assertEqual(memory_store.messages(str(run.taskId)), [])
