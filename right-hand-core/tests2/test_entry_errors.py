"""Behavior checks for the HTTP entry: failure mapping, idempotent replay, and the skill list."""

import unittest
import uuid
from unittest.mock import AsyncMock, patch

from fastapi.testclient import TestClient
from pydantic import ValidationError

from contracts.agent_api import Operation, RunRequest, TaskStatus
from entry import main
from graph import build


def run_request(task_id: uuid.UUID | None = None) -> RunRequest:
    return RunRequest(
        taskId=task_id or uuid.uuid4(),
        canvasId=uuid.uuid4(),
        canvasVersion=1,
        prompt="Draw a two beat storyboard",
    )


def pydantic_validation_error() -> ValidationError:
    try:
        Operation.model_validate({})
    except ValidationError as error:
        return error
    raise AssertionError("Operation.model_validate accepted an empty payload")


class CreateRunTest(unittest.IsolatedAsyncioTestCase):
    async def test_successful_run_returns_succeeded_with_operations(self):
        run = run_request()
        with patch.object(main, "run_task", AsyncMock(return_value=[])):
            response = await main.create_run(run)

        self.assertEqual(response.status, TaskStatus.SUCCEEDED)
        self.assertEqual(response.operations, [])
        self.assertIsNone(response.error)
        self.assertFalse(response.replayed)

    async def test_pydantic_validation_failure_maps_to_agent_invalid_input(self):
        run = run_request()
        with patch.object(main, "run_task", AsyncMock(side_effect=pydantic_validation_error())):
            response = await main.create_run(run)

        self.assertEqual(response.status, TaskStatus.FAILED)
        self.assertIsNotNone(response.error)
        self.assertEqual(response.error.code, "AGENT_INVALID_INPUT")

    async def test_other_failures_map_to_agent_failed(self):
        run = run_request()
        with patch.object(main, "run_task", AsyncMock(side_effect=RuntimeError("provider down"))):
            response = await main.create_run(run)

        self.assertEqual(response.status, TaskStatus.FAILED)
        self.assertIsNotNone(response.error)
        self.assertEqual(response.error.code, "AGENT_FAILED")

    async def test_repeated_task_id_replays_the_recorded_response_without_rerunning(self):
        run = run_request()
        run_task = AsyncMock(return_value=[])
        with patch.object(main, "run_task", run_task):
            first = await main.create_run(run)
            second = await main.create_run(run)

        self.assertFalse(first.replayed)
        self.assertTrue(second.replayed)
        self.assertEqual(run_task.await_count, 1)

    async def test_skill_list_returns_the_loaded_skill_names_and_versions(self):
        response = main.list_skill_versions()

        descriptors = {(skill.name, skill.version) for skill in response.skills}
        self.assertIn(("storyboard", 1), descriptors)

    async def test_graph_validation_errors_reach_the_entry_as_invalid_input(self):
        run = run_request()
        with patch.object(build, "complete", AsyncMock(side_effect=[("plan", 1, 1), ("one beat", 1, 1)])):
            with patch.object(
                build.Operation,
                "model_validate",
                side_effect=pydantic_validation_error(),
            ):
                response = await main.create_run(run)

        self.assertEqual(response.error.code, "AGENT_INVALID_INPUT")


class RoutesTest(unittest.TestCase):
    def test_health_and_skills_routes_are_wired(self):
        with TestClient(main.app) as client:
            health = client.get("/health")
            skills = client.get("/v1/skills")

        self.assertEqual(health.status_code, 200)
        self.assertEqual(health.json(), {"status": "ok"})
        self.assertEqual(skills.status_code, 200)
        loaded = {(skill["name"], skill["version"]) for skill in skills.json()["skills"]}
        self.assertIn(("storyboard", 1), loaded)
