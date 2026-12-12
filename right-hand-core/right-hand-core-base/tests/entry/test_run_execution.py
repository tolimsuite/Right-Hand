"""Wiring checks for the shared run execution path."""

import asyncio
import tempfile
import threading
import unittest
import uuid
from datetime import UTC, datetime
from pathlib import Path
from unittest.mock import AsyncMock, patch

from checkpoint.approvals import APPROVAL_REQUIRED_CODE, ToolApprovalRequired
from checkpoint.store import RunCheckpointStore, checkpoint_of
from config.settings import Settings
from contracts.agent_api import RunRequest, TaskCheckpoint, TaskStatus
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
        self.assertIsNone(run_task.call_args.kwargs["checkpoints"])
        self.assertEqual(response.status, TaskStatus.SUCCEEDED)


class CheckpointAndUsageTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = RunCheckpointStore(Path(self._temporary.name))

    def test_persisted_progress_is_forwarded_and_returned_on_success(self):
        request = run_request()
        seeded = self.store.save(self.store.start(str(request.taskId)))

        async def fake_run_task(request, settings, **kwargs):
            kwargs["checkpoint_sink"](checkpoint_of(seeded))
            return []

        with patch("entry.run_execution.run_task", AsyncMock(side_effect=fake_run_task)) as run_task:
            response = asyncio.run(
                execute_run(
                    request,
                    run_settings(),
                    FakeRunState(),
                    exporter(),
                    dependencies=RunDependencies(checkpoints=self.store),
                )
            )

        self.assertIs(run_task.call_args.kwargs["checkpoints"], self.store)
        self.assertEqual(response.status, TaskStatus.SUCCEEDED)
        self.assertEqual(response.checkpoint.resumeToken, seeded.resume_token)

    def test_failed_runs_keep_the_persisted_checkpoint_for_resume(self):
        request = run_request()
        seeded = self.store.save(self.store.start(str(request.taskId)))

        async def failing_run_task(request, settings, **kwargs):
            kwargs["checkpoint_sink"](checkpoint_of(seeded))
            raise RuntimeError("provider")

        with patch("entry.run_execution.run_task", AsyncMock(side_effect=failing_run_task)):
            response = asyncio.run(
                execute_run(
                    request,
                    run_settings(),
                    FakeRunState(),
                    exporter(),
                    dependencies=RunDependencies(checkpoints=self.store),
                )
            )

        self.assertEqual(response.status, TaskStatus.FAILED)
        self.assertEqual(response.error.code, "AGENT_FAILED")
        self.assertEqual(response.checkpoint.resumeToken, seeded.resume_token)

    def test_runs_without_a_store_echo_the_request_checkpoint(self):
        checkpoint = TaskCheckpoint(
            providerTaskIds=[],
            artifacts=[],
            resumeToken="request-token",
            updatedAt=datetime.now(UTC),
        )
        request = RunRequest(
            taskId=uuid.uuid4(),
            canvasId=uuid.uuid4(),
            canvasVersion=0,
            prompt="draft a poster",
            checkpoint=checkpoint,
        )
        with patch("entry.run_execution.run_task", AsyncMock(return_value=[])):
            response = asyncio.run(execute_run(request, run_settings(), FakeRunState(), exporter()))

        self.assertEqual(response.checkpoint, checkpoint)

    def test_cancelled_runs_do_not_advertise_a_checkpoint(self):
        state = FakeRunState()
        state.cancelled = True
        request = run_request()
        self.store.save(self.store.start(str(request.taskId)))
        with patch("entry.run_execution.run_task", AsyncMock(return_value=[])):
            response = asyncio.run(
                execute_run(
                    request,
                    run_settings(),
                    state,
                    exporter(),
                    dependencies=RunDependencies(checkpoints=self.store),
                )
            )

        self.assertEqual(response.status, TaskStatus.CANCELLED)
        self.assertIsNone(response.checkpoint)

    def test_token_usage_is_logged_for_billing_reconciliation(self):
        async def fake_run_task(request, settings, **kwargs):
            kwargs["usage_sink"](12, 3)
            return []

        with patch("entry.run_execution.run_task", AsyncMock(side_effect=fake_run_task)):
            with self.assertLogs("entry.run_execution", level="INFO") as logs:
                asyncio.run(execute_run(run_request(), run_settings(), FakeRunState(), exporter()))

        usage_lines = [line for line in logs.output if "run usage" in line]
        self.assertEqual(len(usage_lines), 1)
        self.assertIn("promptTokens=12", usage_lines[0])
        self.assertIn("completionTokens=3", usage_lines[0])


class ApprovalFailureTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = RunCheckpointStore(Path(self._temporary.name))

    def _blocked_run(self, request: RunRequest, state: FakeRunState):
        seeded = self.store.save(self.store.start(str(request.taskId)))

        async def blocked(request, settings, **kwargs):
            kwargs["checkpoint_sink"](checkpoint_of(seeded))
            raise ToolApprovalRequired(str(request.taskId), "approval-token-1", "probe")

        with patch("entry.run_execution.run_task", AsyncMock(side_effect=blocked)):
            with self.assertLogs("entry.run_execution", level="INFO") as logs:
                response = asyncio.run(
                    execute_run(
                        request,
                        run_settings(),
                        state,
                        exporter(),
                        dependencies=RunDependencies(checkpoints=self.store),
                    )
                )
        return response, seeded, logs

    def test_approval_blocked_runs_report_the_contract_code_and_checkpoint(self):
        response, seeded, logs = self._blocked_run(run_request(), FakeRunState())

        self.assertEqual(response.status, TaskStatus.FAILED)
        self.assertEqual(response.error.code, APPROVAL_REQUIRED_CODE)
        self.assertIn("approval-token-1", response.error.message)
        self.assertEqual(response.checkpoint.resumeToken, seeded.resume_token)
        self.assertTrue(any("awaiting tool approval" in line for line in logs.output))

    def test_approval_blocked_runs_leave_no_receipt_so_a_retry_can_resume(self):
        state = FakeRunState()

        self._blocked_run(run_request(), state)

        self.assertIsNone(state.response)
