"""Wiring checks for the shared run execution path."""

import asyncio
import threading
import unittest
import uuid
from unittest.mock import AsyncMock, patch

from config.settings import Settings
from contracts.agent_api import RunRequest, TaskStatus
from entry.run_execution import RunDependencies, execute_run
from observability.tracing import TraceExporter
from sessions.store import SessionStore
from steering.queue import SessionRunQueue


class FakeRunState:
    def __init__(self) -> None:
        self.response = None
        self.cancelled = False
        self.running = False
        self.lock = threading.Lock()

    def is_cancelled(self) -> bool:
        return self.cancelled


def run_settings() -> Settings:
    return Settings(moderation_blocked_terms="", moderation_base_url=None)


def run_request() -> RunRequest:
    return RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0, prompt="draft a poster")


def exporter() -> TraceExporter:
    return TraceExporter.from_settings(Settings())


class ExecuteRunDependencyTest(unittest.TestCase):
    def test_forwards_tools_sessions_steering_and_plan_sink_to_the_graph(self):
        state = FakeRunState()
        sessions = SessionStore()
        steering = SessionRunQueue()
        registry = object()

        async def plan_sink(delta: str) -> None:
            return None

        with patch("entry.run_execution.run_task", AsyncMock(return_value=[])) as run_task:
            response = asyncio.run(
                execute_run(
                    run_request(),
                    run_settings(),
                    state,
                    exporter(),
                    plan_sink=plan_sink,
                    dependencies=RunDependencies(
                        tools=lambda: registry, sessions=sessions, steering=steering
                    ),
                )
            )

        kwargs = run_task.call_args.kwargs
        self.assertIs(kwargs["tools"], registry)
        self.assertIs(kwargs["sessions"], sessions)
        self.assertIs(kwargs["steering"], steering)
        self.assertIs(kwargs["on_plan"], plan_sink)
        self.assertEqual(response.status, TaskStatus.SUCCEEDED)

    def test_tool_registry_failure_fails_the_run(self):
        def unavailable():
            raise RuntimeError("tool registry failed")

        response = asyncio.run(
            execute_run(
                run_request(),
                run_settings(),
                FakeRunState(),
                exporter(),
                dependencies=RunDependencies(tools=unavailable),
            )
        )

        self.assertEqual(response.status, TaskStatus.FAILED)
        self.assertEqual(response.error.code, "AGENT_FAILED")

    def test_cancelled_state_overrides_a_finished_response(self):
        state = FakeRunState()
        state.cancelled = True
        with patch("entry.run_execution.run_task", AsyncMock(return_value=[])):
            response = asyncio.run(execute_run(run_request(), run_settings(), state, exporter()))

        self.assertEqual(response.status, TaskStatus.CANCELLED)

    def test_runs_without_dependencies_leave_the_graph_unwired(self):
        with patch("entry.run_execution.run_task", AsyncMock(return_value=[])) as run_task:
            response = asyncio.run(
                execute_run(run_request(), run_settings(), FakeRunState(), exporter())
            )

        self.assertIsNone(run_task.call_args.kwargs["tools"])
        self.assertIsNone(run_task.call_args.kwargs["sessions"])
        self.assertIsNone(run_task.call_args.kwargs["steering"])
        self.assertEqual(response.status, TaskStatus.SUCCEEDED)
