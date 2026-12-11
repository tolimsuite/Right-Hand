"""Behavior checks for the streamed run entry (contract v1.3)."""

import json
import unittest
import uuid
from typing import Any
from unittest.mock import patch

from fastapi.testclient import TestClient

from entry import main
from graph.build import RunCancelled


def run_payload(task_id: uuid.UUID) -> dict[str, Any]:
    return {
        "taskId": str(task_id),
        "canvasId": str(uuid.uuid4()),
        "canvasVersion": 1,
        "prompt": "draw a two beat storyboard",
    }


def sse_events(body: str) -> list[tuple[str, dict[str, Any]]]:
    events: list[tuple[str, dict[str, Any]]] = []
    for block in body.strip().split("\n\n"):
        name = None
        data = None
        for line in block.splitlines():
            if line.startswith("event: "):
                name = line[len("event: "):]
            elif line.startswith("data: "):
                data = json.loads(line[len("data: "):])
        if name is not None and data is not None:
            events.append((name, data))
    return events


class RunStreamTest(unittest.TestCase):

    def setUp(self) -> None:
        self.client = TestClient(main.app)

    def test_streams_deltas_then_completes(self) -> None:
        task_id = uuid.uuid4()

        async def fake_run(request, settings, is_cancelled=None, on_delta=None, usage_sink=None):
            self.assertIsNotNone(on_delta)
            await on_delta("hello ")
            await on_delta("world")
            if usage_sink is not None:
                usage_sink(3, 2)
            return []

        with patch("entry.run_stream_routes.run_task", new=fake_run), \
                patch("entry.run_stream_routes.emit_run_trace") as trace:
            response = self.client.post("/v1/runs/stream", json=run_payload(task_id))

        trace.assert_called_once()
        self.assertEqual("SUCCEEDED", trace.call_args.args[3])
        self.assertEqual(3, trace.call_args.args[4])
        self.assertEqual(2, trace.call_args.args[5])

        self.assertEqual(200, response.status_code)
        self.assertIn("text/event-stream", response.headers["content-type"])
        events = sse_events(response.text)
        self.assertEqual(["run.delta", "run.delta", "run.completed"], [name for name, _ in events])
        self.assertEqual([1, 2], [data["seq"] for name, data in events[:2]])
        self.assertEqual(["hello ", "world"], [data["delta"] for name, data in events[:2]])
        self.assertEqual("text", events[0][1]["channel"])
        completed = events[-1][1]
        self.assertEqual("SUCCEEDED", completed["status"])
        self.assertFalse(completed["replayed"])

    def test_replays_a_completed_run_without_deltas(self) -> None:
        task_id = uuid.uuid4()

        async def fake_run(request, settings, is_cancelled=None, on_delta=None, usage_sink=None):
            await on_delta("once")
            return []

        with patch("entry.run_stream_routes.run_task", new=fake_run):
            self.client.post("/v1/runs/stream", json=run_payload(task_id))
            replay = self.client.post("/v1/runs/stream", json=run_payload(task_id))

        events = sse_events(replay.text)
        self.assertEqual(["run.completed"], [name for name, _ in events])
        self.assertTrue(events[0][1]["replayed"])

    def test_streams_cancelled_terminal_state(self) -> None:
        task_id = uuid.uuid4()

        async def fake_run(request, settings, is_cancelled=None, on_delta=None, usage_sink=None):
            await on_delta("partial")
            raise RunCancelled

        with patch("entry.run_stream_routes.run_task", new=fake_run):
            response = self.client.post("/v1/runs/stream", json=run_payload(task_id))

        events = sse_events(response.text)
        self.assertEqual("run.delta", events[0][0])
        self.assertEqual("CANCELLED", events[-1][1]["status"])

    def test_maps_agent_failure_to_completed_error(self) -> None:
        task_id = uuid.uuid4()

        async def fake_run(request, settings, is_cancelled=None, on_delta=None, usage_sink=None):
            raise RuntimeError("boom")

        with patch("entry.run_stream_routes.run_task", new=fake_run), \
                patch("entry.run_stream_routes._logger") as logger:
            response = self.client.post("/v1/runs/stream", json=run_payload(task_id))
            logger.exception.assert_called_once()

        events = sse_events(response.text)
        self.assertEqual(["run.completed"], [name for name, _ in events])
        completed = events[0][1]
        self.assertEqual("FAILED", completed["status"])
        self.assertEqual("AGENT_FAILED", completed["error"]["code"])


if __name__ == "__main__":
    unittest.main()
