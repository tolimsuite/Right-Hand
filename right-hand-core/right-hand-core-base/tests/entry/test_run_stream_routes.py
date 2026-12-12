"""Wiring checks for the streamed run endpoint channels."""

import json
import threading
import unittest
import uuid
from unittest.mock import AsyncMock, patch

from fastapi import FastAPI
from fastapi.testclient import TestClient

from config.api import API_PREFIX
from config.settings import Settings
from contracts.agent_api import RunRequest, RunResponse
from entry.run_execution import RunDependencies
from entry.run_stream_routes import create_run_stream_router
from llm.chat import ChatCompletion
from observability.tracing import TraceExporter
from sessions.store import SessionStore


class StreamRunState:
    def __init__(self) -> None:
        self.response: RunResponse | None = None
        self.cancelled = False
        self.running = False
        self.lock = threading.Lock()

    def is_cancelled(self) -> bool:
        return self.cancelled


def parse_events(body: str) -> list[tuple[str, str]]:
    events: list[tuple[str, str]] = []
    for block in body.strip().split("\n\n"):
        name: str | None = None
        data: str | None = None
        for line in block.splitlines():
            if line.startswith("event: "):
                name = line.removeprefix("event: ")
            elif line.startswith("data: "):
                data = line.removeprefix("data: ")
        if name is not None and data is not None:
            events.append((name, data))
    return events


class RunStreamRouteTest(unittest.TestCase):
    def setUp(self):
        self.settings = Settings(moderation_blocked_terms="", moderation_base_url=None)
        self.states: dict[str, StreamRunState] = {}
        self.sessions = SessionStore()
        app = FastAPI()
        app.include_router(
            create_run_stream_router(
                self.settings,
                self._state_of,
                TraceExporter.from_settings(self.settings),
                RunDependencies(sessions=self.sessions),
            )
        )
        self.client = TestClient(app)
        self.addCleanup(self.client.close)

    def _state_of(self, task_id: uuid.UUID) -> StreamRunState:
        return self.states.setdefault(str(task_id), StreamRunState())

    def _request(self) -> RunRequest:
        return RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0,
                          prompt="draft a warm gradient poster")

    def _stream(self, request: RunRequest) -> list[tuple[str, str]]:
        with self.client.stream(
            "POST", API_PREFIX + "/runs/stream", json=request.model_dump(mode="json")
        ) as response:
            self.assertEqual(response.status_code, 200)
            return parse_events("".join(response.iter_text()))

    def test_streams_plan_progress_and_text_before_completion(self):
        request = self._request()

        async def stream_chat(messages, settings, *, tools=(), on_text=None):
            await on_text("Final ")
            await on_text("answer")
            return ChatCompletion(content="Final answer")

        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 2, 1))), patch(
            "graph.build.stream_chat", stream_chat
        ):
            events = self._stream(request)

        self.assertEqual(events[-1][0], "run.completed")
        deltas = [json.loads(data) for name, data in events if name == "run.delta"]
        self.assertEqual({payload["channel"] for payload in deltas}, {"plan", "text"})
        plan_text = "".join(payload["delta"] for payload in deltas if payload["channel"] == "plan")
        self.assertIn("Plan the beats.", plan_text)
        text = "".join(payload["delta"] for payload in deltas if payload["channel"] == "text")
        self.assertEqual(text, "Final answer")
        self.assertEqual([payload["seq"] for payload in deltas], sorted(payload["seq"] for payload in deltas))
        completed = json.loads(events[-1][1])
        self.assertEqual(completed["status"], "SUCCEEDED")
        self.assertEqual(len(completed["operations"]), 1)
        transcript = self.sessions.messages(str(request.taskId))
        self.assertEqual([message.role for message in transcript], ["user", "assistant"])
        self.assertFalse(self._state_of(request.taskId).running)

    def test_replays_only_the_completion_for_a_finished_run(self):
        request = self._request()
        state = self._state_of(request.taskId)
        state.response = RunResponse(
            taskId=request.taskId, status="SUCCEEDED", operations=[]
        )

        events = self._stream(request)

        self.assertEqual([name for name, _data in events], ["run.completed"])
        self.assertEqual(json.loads(events[0][1])["replayed"], True)

    def test_returns_conflict_while_the_run_is_in_progress(self):
        request = self._request()
        self._state_of(request.taskId).running = True

        response = self.client.post(
            API_PREFIX + "/runs/stream", json=request.model_dump(mode="json")
        )

        self.assertEqual(response.status_code, 409)
        self.assertEqual(response.json()["code"], "RUN_IN_PROGRESS")
