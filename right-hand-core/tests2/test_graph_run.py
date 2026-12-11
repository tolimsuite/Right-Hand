"""Behavior checks for the multi-node agent graph and its canvas operation batches."""

import unittest
import uuid
from unittest.mock import AsyncMock, patch

from config.settings import Settings
from contracts.agent_api import RunRequest
from graph import build
from write import store as memory_store

CANVAS_ID = uuid.UUID("11111111-1111-1111-1111-111111111111")
MODEL_REPLY = ("First beat: open on the harbour.\n\nSecond beat: cut to the lighthouse.", 10, 20)


def request(options: dict[str, object] | None = None) -> RunRequest:
    return RunRequest(
        taskId=uuid.uuid4(),
        canvasId=CANVAS_ID,
        canvasVersion=7,
        prompt="Storyboard a short harbour scene",
        options=options,
    )


class GraphRunTest(unittest.IsolatedAsyncioTestCase):
    async def test_run_task_builds_one_operation_per_generated_paragraph(self):
        run = request()
        complete = AsyncMock(side_effect=[("plan text", 5, 5), MODEL_REPLY])
        with patch.object(build, "complete", complete):
            operations = await build.run_task(run, Settings())

        self.assertEqual(len(operations), 2)
        for index, operation in enumerate(operations, start=1):
            self.assertEqual(operation.type, "element.add")
            self.assertEqual(operation.taskId, run.taskId)
            self.assertEqual(operation.target.canvasId, CANVAS_ID)
            self.assertEqual(operation.canvasVersion, 7)
            self.assertEqual(operation.idempotencyKey, f"{run.taskId}-op-{index}")
            self.assertIsInstance(operation.operationId, uuid.UUID)
            node = operation.params["node"]
            self.assertEqual(node["type"], "text")
            self.assertIsInstance(uuid.UUID(node["id"]), uuid.UUID)
            self.assertGreater(node["width"], 0)
            self.assertGreater(node["height"], 0)
        self.assertEqual(operations[0].params["node"]["data"]["content"], "First beat: open on the harbour.")
        self.assertGreater(
            operations[1].params["node"]["y"],
            operations[0].params["node"]["y"],
        )

    async def test_run_task_caps_generated_paragraphs_at_three_operations(self):
        generated = "\n\n".join(f"Beat {number}." for number in range(1, 6))
        complete = AsyncMock(side_effect=[("plan text", 5, 5), (generated, 10, 20)])
        with patch.object(build, "complete", complete):
            operations = await build.run_task(request(), Settings())

        self.assertEqual(len(operations), 3)
        self.assertIn("Beat 5.", operations[2].params["node"]["data"]["content"])

    async def test_run_task_passes_stream_deltas_through_the_sink(self):
        received: list[str] = []

        async def on_delta(delta: str) -> None:
            received.append(delta)

        async def fake_stream(prompt, settings, sink):
            await sink("First")
            return MODEL_REPLY

        with patch.object(build, "complete", AsyncMock(return_value=("plan text", 5, 5))), \
                patch.object(build, "stream_complete", side_effect=fake_stream):
            operations = await build.run_task(request(), Settings(), on_delta=on_delta)

        self.assertEqual(["First"], received)
        self.assertEqual(2, len(operations))

    async def test_run_task_uses_the_requested_skill_version(self):
        run = request({"skillName": "storyboard", "skillVersion": 1})
        complete = AsyncMock(side_effect=[("plan text", 5, 5), MODEL_REPLY])
        with patch.object(build, "complete", complete):
            await build.run_task(run, Settings())

        plan_prompt = complete.await_args_list[0].args[0]
        self.assertIn("# Skill storyboard@1", plan_prompt)
        self.assertIn("Storyboard a short harbour scene", plan_prompt)

    async def test_run_task_rejects_an_unknown_skill(self):
        run = request({"skillName": "missing-skill"})
        with patch.object(build, "complete", AsyncMock(side_effect=[("plan text", 5, 5), MODEL_REPLY])):
            with self.assertRaises(LookupError) as raised:
                await build.run_task(run, Settings())

        self.assertEqual(str(raised.exception), "skill_not_found: missing-skill")

    async def test_run_task_rejects_an_empty_generation(self):
        complete = AsyncMock(side_effect=[("plan text", 5, 5), ("   ", 10, 20)])
        with patch.object(build, "complete", complete):
            with self.assertRaises(RuntimeError) as raised:
                await build.run_task(request(), Settings())

        self.assertEqual(str(raised.exception), "agent_empty_generation")

    async def test_run_task_appends_the_generated_text_to_memory(self):
        run = request()
        complete = AsyncMock(side_effect=[("plan text", 5, 5), MODEL_REPLY])
        with patch.object(build, "complete", complete):
            await build.run_task(run, Settings())

        messages = memory_store.messages(str(run.taskId))
        self.assertEqual(messages[-1].message, MODEL_REPLY[0])

    async def test_run_task_keeps_operations_when_the_memory_write_fails(self):
        complete = AsyncMock(side_effect=[("plan text", 5, 5), MODEL_REPLY])
        with (
            patch.object(build, "complete", complete),
            patch.object(build.memory_store, "append", side_effect=RuntimeError("memory offline")),
            self.assertLogs("graph.build", level="WARNING"),
        ):
            operations = await build.run_task(request(), Settings())

        self.assertEqual(len(operations), 2)
