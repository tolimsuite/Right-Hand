"""Behavior checks for the run dependency memory wiring and the generation log."""

import asyncio
import json
import tempfile
import threading
import unittest
import uuid
from pathlib import Path
from unittest.mock import AsyncMock, patch

from config.settings import Settings
from contracts.agent_api import RunRequest, TaskStatus
from entry.run_execution import RunDependencies, execute_run
from observability.tracing import TraceExporter
from write.generation_log import log_path, query
from write.persistence import MemoryStore, open_store


class FakeRunState:
    def __init__(self) -> None:
        self.response = None
        self.cancelled = False
        self.running = False
        self.lock = threading.Lock()

    def is_cancelled(self) -> bool:
        return self.cancelled


def run_settings(**overrides) -> Settings:
    options = {"moderation_blocked_terms": "", "moderation_base_url": None}
    options.update(overrides)
    return Settings(**options)


def run_request() -> RunRequest:
    return RunRequest(
        taskId=uuid.uuid4(),
        canvasId=uuid.uuid4(),
        canvasVersion=0,
        prompt="Design a poster about warm gradients",
    )


def exporter() -> TraceExporter:
    return TraceExporter.from_settings(Settings())


class RunMemoryDependencyTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def test_execute_run_forwards_the_memory_store_to_the_graph(self):
        with patch("entry.run_execution.run_task", AsyncMock(return_value=[])) as run_task:
            response = asyncio.run(
                execute_run(
                    run_request(),
                    run_settings(memory_dir=self._temporary.name),
                    FakeRunState(),
                    exporter(),
                    dependencies=RunDependencies(memory=self.store),
                )
            )

        self.assertIs(run_task.call_args.kwargs["memory"], self.store)
        self.assertEqual(response.status, TaskStatus.SUCCEEDED)

    def test_runs_without_dependencies_leave_the_memory_store_unset(self):
        with patch("entry.run_execution.run_task", AsyncMock(return_value=[])) as run_task:
            asyncio.run(
                execute_run(
                    run_request(),
                    run_settings(memory_dir=self._temporary.name),
                    FakeRunState(),
                    exporter(),
                )
            )

        self.assertIsNone(run_task.call_args.kwargs["memory"])


class GenerationLogTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        self.path = log_path(self.directory)

    def _settings(self) -> Settings:
        return run_settings(memory_dir=str(self.directory))

    def test_a_successful_run_appends_one_generation_record_without_prompt_text(self):
        request = run_request()

        async def fake_run_task(request, settings, **kwargs):
            kwargs["usage_sink"](11, 5)
            return []

        with patch("entry.run_execution.run_task", AsyncMock(side_effect=fake_run_task)):
            response = asyncio.run(
                execute_run(request, self._settings(), FakeRunState(), exporter())
            )

        self.assertEqual(response.status, TaskStatus.SUCCEEDED)
        rows = query(self.path)
        self.assertEqual(len(rows), 1)
        row = rows[0]
        self.assertEqual(row["session_id"], str(request.taskId))
        self.assertEqual(row["prompt_name"], "generator")
        self.assertEqual(row["model"], self._settings().inference_model)
        self.assertEqual((row["prompt_tokens"], row["completion_tokens"]), (11, 5))
        self.assertIn("latency_ms", row)
        written = json.dumps(row)
        self.assertNotIn("prompt", row)
        self.assertNotIn(request.prompt, written)

    def test_failed_runs_do_not_append_a_generation_record(self):
        with patch("entry.run_execution.run_task", AsyncMock(side_effect=RuntimeError("provider"))):
            with self.assertLogs("entry.run_execution", level="ERROR"):
                response = asyncio.run(
                    execute_run(run_request(), self._settings(), FakeRunState(), exporter())
                )

        self.assertEqual(response.status, TaskStatus.FAILED)
        self.assertEqual(query(self.path), [])
