"""Wiring checks for the /runs routes assembled in the entry point."""

import tempfile
import unittest
import uuid
from pathlib import Path
from unittest.mock import AsyncMock, patch

from fastapi.testclient import TestClient

from config.api import API_PREFIX
from contracts.agent_api import RunRequest, RunResponse, TaskStatus
from entry import main as entry_main
from entry.run_execution import RunDependencies
from write.persistence import open_store


class RunRouteWiringTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        store = open_store(Path(self._temporary.name))
        self.addCleanup(store.close)
        self._previous_store = entry_main._memory_store
        entry_main._memory_store = store
        self.addCleanup(self._restore_store)

    def _restore_store(self) -> None:
        entry_main._memory_store = self._previous_store

    def test_run_dependencies_share_sessions_and_steering(self):
        dependencies = entry_main._run_dependencies()

        self.assertIsInstance(dependencies, RunDependencies)
        self.assertIs(dependencies.sessions, entry_main._sessions)
        self.assertIs(dependencies.steering, entry_main._steering)
        self.assertIn("finish", dependencies.tools().names())

    def test_memory_document_tool_round_trips_through_the_store(self):
        registry = entry_main._run_dependencies().tools()

        self.assertEqual(
            registry.get("memory_doc_read").handler({"session_id": "run-doc"}), {"document": ""}
        )
        self.assertEqual(
            registry.get("memory_doc_merge_save").handler(
                {"session_id": "run-doc", "content": "- preference: warm gradients"}
            ),
            {"document": "- preference: warm gradients"},
        )
        self.assertEqual(
            registry.get("memory_doc_read").handler({"session_id": "run-doc"}),
            {"document": "- preference: warm gradients"},
        )

    def test_create_run_executes_with_wired_dependencies(self):
        request = RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0, prompt="draft a poster")
        expected = RunResponse(taskId=request.taskId, status=TaskStatus.SUCCEEDED, operations=[])
        client = TestClient(entry_main.app)
        self.addCleanup(client.close)

        with patch("entry.main.execute_run", AsyncMock(return_value=expected)) as execute_run:
            response = client.post(API_PREFIX + "/runs", json=request.model_dump(mode="json"))

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "SUCCEEDED")
        dependencies = execute_run.call_args.kwargs["dependencies"]
        self.assertIsInstance(dependencies, RunDependencies)
        self.assertIs(dependencies.sessions, entry_main._sessions)

    def test_create_run_returns_conflict_while_the_task_is_running(self):
        request = RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0, prompt="draft a poster")
        state = entry_main._run_state(request.taskId)
        self.addCleanup(entry_main._runs.pop, str(request.taskId), None)
        state.running = True
        client = TestClient(entry_main.app)
        self.addCleanup(client.close)

        response = client.post(API_PREFIX + "/runs", json=request.model_dump(mode="json"))

        self.assertEqual(response.status_code, 409)
        self.assertEqual(response.json()["code"], "RUN_IN_PROGRESS")

    def test_create_run_replays_a_finished_run(self):
        request = RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0, prompt="draft a poster")
        state = entry_main._run_state(request.taskId)
        self.addCleanup(entry_main._runs.pop, str(request.taskId), None)
        state.response = RunResponse(taskId=request.taskId, status=TaskStatus.SUCCEEDED, operations=[])
        client = TestClient(entry_main.app)
        self.addCleanup(client.close)

        response = client.post(API_PREFIX + "/runs", json=request.model_dump(mode="json"))

        self.assertEqual(response.status_code, 200)
        self.assertTrue(response.json()["replayed"])

    def test_create_run_releases_the_running_slot(self):
        request = RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0, prompt="draft a poster")
        state = entry_main._run_state(request.taskId)
        self.addCleanup(entry_main._runs.pop, str(request.taskId), None)
        expected = RunResponse(taskId=request.taskId, status=TaskStatus.SUCCEEDED, operations=[])
        client = TestClient(entry_main.app)
        self.addCleanup(client.close)

        with patch("entry.main.execute_run", AsyncMock(return_value=expected)):
            response = client.post(API_PREFIX + "/runs", json=request.model_dump(mode="json"))

        self.assertEqual(response.status_code, 200)
        self.assertFalse(state.running)
